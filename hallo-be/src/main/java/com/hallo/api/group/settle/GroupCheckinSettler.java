package com.hallo.api.group.settle;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import com.hallo.api.common.dto.Message;
import com.hallo.api.common.dto.MessageUserRef;
import com.hallo.api.common.dto.User;
import com.hallo.api.common.enums.UserEventType;
import com.hallo.api.common.vo.CheckinSegment;
import com.hallo.api.common.vo.MarkdownSegment;
import com.hallo.api.common.vo.MentionSegment;
import com.hallo.api.common.vo.MessageSegment;
import com.hallo.api.components.ws.WsMessageSender;
import com.hallo.api.group.mapper.GroupCheckinMapper;
import com.hallo.api.group.mapper.GroupUserMapper;
import com.hallo.api.group.mapper.model.GroupCheckinModel;
import com.hallo.api.group.mapper.model.GroupCheckinRecordModel;
import com.hallo.api.group.mapper.model.GroupUserModel;
import com.hallo.api.group.mapper.parameter.GroupCheckinParameter;
import com.hallo.api.shared.mapper.model.GroupRepositoryModel;
import com.hallo.api.shared.mapper.model.MessageRepositoryModel;
import com.hallo.api.shared.mapper.parameter.GroupRepositoryParam;
import com.hallo.api.shared.repository.GroupMessageRepository;
import com.hallo.api.shared.repository.GroupRepository;
import com.hallo.fw.context.SpaceContext;
import com.hallo.fw.context.SpaceScope;
import com.hallo.fw.context.UserCache;
import com.hallo.fw.util.FWDate;
import com.hallo.fw.util.FWList;
import com.hallo.fw.util.TxUtil;

import lombok.RequiredArgsConstructor;

/**
 * 群签到超时结算：排定一次性定时器 + 截止结算 + 启动兜底。
 * 供 service 的用户操作与 StartupSettleRunner 共用（非 service 组件）。
 */
@Component
@RequiredArgsConstructor
public class GroupCheckinSettler {

  private static final Logger log = LoggerFactory.getLogger(GroupCheckinSettler.class);

  /** 进行中 */
  private static final int STATUS_ACTIVE = 0;
  /** 已结束 */
  private static final int STATUS_CLOSED = 1;
  /** 催办消息最多存储的未签到用户数（控制消息体积），超出由尾段"等 N 人"表达 */
  private static final int MAX_MENTIONS = 20;

  /** 应用内跳转协议前缀：hallo://checkin/{id}（前端 markdown 链接点击拦截后打开签到详情） */
  private static final String CHECKIN_LINK_PREFIX = "hallo://checkin/";

  private final GroupRepository groupRepository;
  private final GroupUserMapper groupUserMapper;
  private final GroupCheckinMapper checkinMapper;
  private final GroupMessageRepository groupMessageRepository;
  private final UserCache userCache;
  private final WsMessageSender wsMessageSender;
  private final TaskScheduler groupCheckinTaskScheduler;
  private final TransactionTemplate transactionTemplate;

  /**
   * 排定"截止前1小时自动提醒 / 截止自动结束"两个一次性定时。
   * 创建时距截止不足1小时也照常排（过去时刻 → 立即触发一次提醒），与固定规则一致。
   */
  public void scheduleDeadlineTasks(String groupUid, Long checkinId, LocalDateTime deadline) {
    Instant deadlineInstant = deadline.atZone(ZoneId.systemDefault()).toInstant();
    scheduleAutoRemind(groupUid, checkinId, deadlineInstant.minus(Duration.ofHours(1)));
    scheduleAutoEnd(groupUid, checkinId, deadlineInstant);
  }

  /**
   * 启动兜底：结算当前空间内重启期间丢失定时器的进行中签到。
   * 由 StartupSettleRunner 逐空间回放 SpaceContext 后调用。
   *
   * <p>
   * 已过截止 → 立即补结束；未到截止 → 重排到点自动结束，
   * 提醒时刻（截止前1小时）已过但未截止的"末小时窗口"不补发提醒，避免重复 @。
   */
  public void settleCheckinsForCurrentSpace(LocalDateTime now) {
    Long spaceId = SpaceContext.requireSpaceId();
    Instant nowInstant = now.atZone(ZoneId.systemDefault()).toInstant();
    for (GroupCheckinModel checkin : checkinMapper.getCheckins(new GroupCheckinParameter()
        .setSpaceId(spaceId)
        .setStatus(0))) {
      if (checkin.getDeadline() == null) {
        continue;
      }
      GroupRepositoryModel group = resolveGroup(checkin.getGroupId());
      if (group == null) {
        continue;
      }
      Instant deadlineInstant = checkin.getDeadline().atZone(ZoneId.systemDefault()).toInstant();
      if (!deadlineInstant.isAfter(nowInstant)) {
        safelySettle("启动补结束", () -> settleAutoEnd(group.getUid(), checkin.getId()));
        continue;
      }
      safelySettle("启动重排结束", () -> scheduleAutoEnd(group.getUid(), checkin.getId(), deadlineInstant));
      Instant remindAt = deadlineInstant.minus(Duration.ofHours(1));
      if (remindAt.isAfter(nowInstant)) {
        safelySettle("启动重排提醒", () -> scheduleAutoRemind(group.getUid(), checkin.getId(), remindAt));
      }
    }
  }

  /**
   * 结束签到核心：状态守卫置终态 → 写回卡片快照 → 广播 CHECKIN_CLOSED。
   * 手动结束（@Transactional）与定时结束共用；updateStatus 的 0 守卫保证并发/重复幂等。
   *
   * @return 是否本次真正执行了结束（false 表示已被并发/重复结束）
   */
  public boolean doClose(GroupRepositoryModel group, Long checkinId, Long operatorUserId) {
    if (checkinMapper.updateStatus(checkinId, STATUS_CLOSED, operatorUserId, SpaceContext.requireSpaceId()) == 0) {
      return false; // 已被并发/重复结束
    }
    List<GroupCheckinRecordModel> users = checkinMapper.getUsersByCheckinId(group.getId(), checkinId,
        SpaceContext.requireSpaceId());

    // 定位本签到对应的卡片消息，把终态快照写回 jsonb
    Long messageId = groupMessageRepository.getCheckinMessageId(group.getId(), checkinId);
    CheckinSegment closedSegment = null;
    if (messageId != null) {
      MessageRepositoryModel messageModel = groupMessageRepository.getMessageById(messageId);
      if (messageModel != null && messageModel.getContent() != null) {
        for (MessageSegment seg : messageModel.getContent()) {
          if (seg instanceof CheckinSegment segment && checkinId.equals(segment.getCheckinId())) {
            segment.setStatus(STATUS_CLOSED);
            segment.setCompletedCount(countSigned(users));
            segment.setTotalCount(users.size());
            closedSegment = segment;
            break;
          }
        }
        if (closedSegment != null) {
          groupMessageRepository.updateContent(messageId, messageModel.getContent(), operatorUserId);
        }
      }
    }
    if (closedSegment == null) {
      // 卡片消息缺失（异常兜底），仍广播一份终态段供客户端就地更新
      GroupCheckinModel checkin = FWList.first(checkinMapper.getCheckins(new GroupCheckinParameter()
          .setSpaceId(SpaceContext.requireSpaceId())
          .setId(checkinId)));
      closedSegment = buildSegment(checkin, users);
    }

    Map<String, Object> payload = new HashMap<>();
    payload.put("eventType", UserEventType.CHECKIN_CLOSED.name());
    payload.put("groupUid", group.getUid());
    payload.put("checkinId", checkinId);
    payload.put("messageId", messageId);
    payload.put("segment", closedSegment);
    List<GroupUserModel> members = groupUserMapper.getUsersByGroupId(group.getId(), SpaceContext.requireSpaceId());
    broadcastCheckinEvent(payload, null, members);
    return true;
  }

  /**
   * 发送催办/自动提醒：HalloBot 群消息，与人类消息同形态（markdown 文本 + @ 提醒段）。
   * 文案由后端拼装（含 hallo:// 跳转链接与"等 N 人"截断文案）；
   * 文本末尾的字面 &lt;br&gt; 让前端把 @ 提醒段换行展示（marked 原样透传，单段仍判行内）；
   * @ 提醒段携带未签到成员 uid（前端渲染高亮，通知带"提到你"前缀）。
   *
   * @param checkin 需为进行中（本方法内不判状态，调用方保证）
   * @param auto    是否为截止前自动提醒（文案带截止时间）
   */
  public void sendReminder(GroupRepositoryModel group, GroupCheckinModel checkin, boolean auto) {
    List<GroupCheckinRecordModel> unsigned = checkinMapper
        .getUsersByCheckinId(group.getId(), checkin.getId(), SpaceContext.requireSpaceId()).stream()
        .filter(u -> u.getCheckinTime() == null)
        .collect(Collectors.toList());
    if (unsigned.isEmpty()) {
      return; // 全部已签到，无需打扰
    }
    User bot = userCache.getHalloBot();
    if (bot == null || bot.getId() == null || bot.getUid() == null) {
      return;
    }

    StringBuilder text = new StringBuilder("📋 签到『").append(escapeMarkdown(checkin.getTitle())).append("』");
    if (auto && checkin.getDeadline() != null) {
      text.append("将于 ").append(formatDeadlineText(checkin.getDeadline())).append(" 截止，尚有 ");
    } else {
      text.append("尚有 ");
    }
    text.append(unsigned.size()).append(" 人未完成。 [去签到](")
        .append(CHECKIN_LINK_PREFIX).append(checkin.getId()).append(")<br>");

    List<MessageSegment> segments = new ArrayList<>();
    segments.add(new MarkdownSegment(text.toString()));
    // @ 未签到成员（截断存储控制消息体积），超出部分由尾段"等 N 人"表达
    for (GroupCheckinRecordModel u : unsigned.stream().limit(MAX_MENTIONS).collect(Collectors.toList())) {
      segments.add(new MentionSegment(u.getUid(), u.getNickname()));
    }
    if (unsigned.size() > MAX_MENTIONS) {
      segments.add(new MarkdownSegment("等 " + unsigned.size() + " 人"));
    }
    sendBotMessage(group, bot, segments);
  }

  /** 按签到模型构造卡片片段（status 由调用方表达：create=进行中，close 前会置为已结束） */
  public CheckinSegment buildSegment(GroupCheckinModel checkin, List<GroupCheckinRecordModel> users) {
    CheckinSegment segment = new CheckinSegment();
    segment.setCheckinId(checkin.getId());
    segment.setTitle(checkin.getTitle());
    segment.setDescription(checkin.getDescription());
    segment.setDeadline(FWDate.toEpochMs(checkin.getDeadline()));
    segment.setStatus(checkin.getStatus() == null ? STATUS_ACTIVE : checkin.getStatus());
    segment.setCompletedCount(users == null ? 0 : countSigned(users));
    segment.setTotalCount(users == null ? 0 : users.size());
    return segment;
  }

  public int countSigned(List<GroupCheckinRecordModel> users) {
    int count = 0;
    for (GroupCheckinRecordModel u : users) {
      if (u.getCheckinTime() != null) {
        count++;
      }
    }
    return count;
  }

  /**
   * 广播签到事件给群内成员（可排除某人）。
   */
  public void broadcastCheckinEvent(Map<String, Object> payload, Long excludeUserId, List<GroupUserModel> members) {
    TxUtil.runAfterCommit(() -> {
      for (GroupUserModel user : members) {
        if (excludeUserId != null && user.getId().equals(excludeUserId)) {
          continue;
        }
        wsMessageSender.sendUserEvent(user.getUid(), payload);
      }
    });
  }

  public GroupRepositoryModel getGroupOrNull(String groupUid) {
    GroupRepositoryParam param = new GroupRepositoryParam();
    param.setUid(groupUid);
    List<GroupRepositoryModel> groups = groupRepository.getGroupList(param);
    return FWList.isEmpty(groups) ? null : groups.get(0);
  }

  // ==================== 私有方法 ====================

  private void scheduleAutoRemind(String groupUid, Long checkinId, Instant remindAt) {
    SpaceScope scope = SpaceContext.current();
    groupCheckinTaskScheduler.schedule(
        () -> SpaceContext.runWith(scope, () -> safelySettle("签到自动提醒", () -> settleAutoRemind(groupUid, checkinId))),
        remindAt);
  }

  private void scheduleAutoEnd(String groupUid, Long checkinId, Instant deadlineInstant) {
    SpaceScope scope = SpaceContext.current();
    groupCheckinTaskScheduler.schedule(
        () -> SpaceContext.runWith(scope, () -> safelySettle("签到自动结束", () -> settleAutoEnd(groupUid, checkinId))),
        deadlineInstant);
  }

  /** 自动提醒：截止前1小时由 HalloBot 在群里 @ 未签到成员 */
  private void settleAutoRemind(String groupUid, Long checkinId) {
    GroupRepositoryModel group = getGroupOrNull(groupUid);
    if (group == null) {
      return;
    }
    GroupCheckinModel checkin = FWList.first(checkinMapper.getCheckins(new GroupCheckinParameter()
        .setSpaceId(SpaceContext.requireSpaceId())
        .setId(checkinId)));
    if (checkin == null || checkin.getStatus() == null || checkin.getStatus() != STATUS_ACTIVE) {
      return;
    }
    transactionTemplate.executeWithoutResult(status -> sendReminder(group, checkin, true));
  }

  /** 自动结束：截止时间到，把签到置为已结束并写回卡片终态快照 */
  private void settleAutoEnd(String groupUid, Long checkinId) {
    GroupRepositoryModel group = getGroupOrNull(groupUid);
    if (group == null) {
      return;
    }
    GroupCheckinModel checkin = FWList.first(checkinMapper.getCheckins(new GroupCheckinParameter()
        .setSpaceId(SpaceContext.requireSpaceId())
        .setId(checkinId)));
    if (checkin == null || checkin.getStatus() == null || checkin.getStatus() != STATUS_ACTIVE) {
      return;
    }
    // 定时任务无登录上下文，以发起人名义收尾；真正结束时补发截止汇总
    transactionTemplate.executeWithoutResult(status -> {
      if (doClose(group, checkinId, checkin.getCreatedUserId())) {
        sendClosedSummary(group, checkin);
      }
    });
  }

  /**
   * 截止收尾汇总：自动结束时若仍有未签到成员，由 HalloBot 发一条最终汇总并 @ 未完成者。
   * 全员已签则不发，避免无意义打扰。
   */
  private void sendClosedSummary(GroupRepositoryModel group, GroupCheckinModel checkin) {
    List<GroupCheckinRecordModel> users = checkinMapper.getUsersByCheckinId(group.getId(), checkin.getId(),
        SpaceContext.requireSpaceId());
    List<GroupCheckinRecordModel> unsigned = users.stream()
        .filter(u -> u.getCheckinTime() == null)
        .collect(Collectors.toList());
    if (unsigned.isEmpty()) {
      return; // 全员已签到，无需打扰
    }
    User bot = userCache.getHalloBot();
    if (bot == null || bot.getId() == null || bot.getUid() == null) {
      return;
    }

    StringBuilder text = new StringBuilder("📋 签到『").append(escapeMarkdown(checkin.getTitle())).append("』已截止，共 ")
        .append(countSigned(users)).append("/").append(users.size()).append(" 人完成签到。以下成员尚未完成：<br>");

    List<MessageSegment> segments = new ArrayList<>();
    segments.add(new MarkdownSegment(text.toString()));
    for (GroupCheckinRecordModel u : unsigned.stream().limit(MAX_MENTIONS).collect(Collectors.toList())) {
      segments.add(new MentionSegment(u.getUid(), u.getNickname()));
    }
    if (unsigned.size() > MAX_MENTIONS) {
      segments.add(new MarkdownSegment("等 " + unsigned.size() + " 人"));
    }
    sendBotMessage(group, bot, segments);
  }

  /** 发送机器人群消息：落库后广播给除机器人外的成员 */
  private void sendBotMessage(GroupRepositoryModel group, User bot, List<MessageSegment> segments) {
    MessageRepositoryModel messageModel = new MessageRepositoryModel()
        .setFromId(bot.getId())
        .setToId(group.getId())
        .setContent(segments)
        .setStatus(0)
        .setRead(0)
        .setTimestamp(LocalDateTime.now())
        .setCreatedUserId(bot.getId())
        .setUpdatedUserId(bot.getId());
    groupMessageRepository.add(messageModel);

    Message message = new Message();
    message.setId(messageModel.getId());
    message.setFrom(MessageUserRef.of(bot));
    message.setTo(MessageUserRef.of(group));
    message.setContent(segments);
    message.setStatus(0);
    message.setTimestamp(FWDate.toEpochMs(messageModel.getTimestamp()));

    List<String> memberUids = groupUserMapper.getUsersByGroupId(group.getId(), SpaceContext.requireSpaceId()).stream()
        .map(GroupUserModel::getUid)
        .filter(uid -> !bot.getUid().equals(uid)) // 排除机器人自身回声
        .collect(Collectors.toList());
    TxUtil.runAfterCommit(() -> wsMessageSender.sendMessageEvent(memberUids, message));
  }

  /**
   * 截止时间展示文案：当天 → "今天 HH:mm"，跨天 → "yyyy-MM-dd HH:mm"（与前端 formatDeadlineText 一致）
   */
  private String formatDeadlineText(LocalDateTime deadline) {
    if (deadline == null) {
      return "";
    }
    if (deadline.toLocalDate().equals(LocalDate.now())) {
      return "今天 " + deadline.format(DateTimeFormatter.ofPattern("HH:mm"));
    }
    return deadline.format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"));
  }

  /** markdown 特殊字符转义（标题来自用户输入，避免破坏消息 markdown 结构） */
  private String escapeMarkdown(String text) {
    if (text == null) {
      return "";
    }
    return text.replace("\\", "\\\\")
        .replace("[", "\\[")
        .replace("]", "\\]")
        .replace("(", "\\(")
        .replace(")", "\\)");
  }

  /** 由 groupId 反查群（启动兜底用） */
  private GroupRepositoryModel resolveGroup(Long groupId) {
    if (groupId == null) {
      return null;
    }
    GroupRepositoryParam param = new GroupRepositoryParam();
    param.setId(groupId);
    List<GroupRepositoryModel> groups = groupRepository.getGroupList(param);
    return (groups == null || groups.isEmpty()) ? null : groups.get(0);
  }

  private void safelySettle(String scene, Runnable task) {
    try {
      task.run();
    } catch (Exception e) {
      log.error("群签到{}异常", scene, e);
    }
  }
}
