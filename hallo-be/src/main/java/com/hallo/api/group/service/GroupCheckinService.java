package com.hallo.api.group.service;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.hallo.api.common.dto.Message;
import com.hallo.api.common.dto.MessageUserRef;
import com.hallo.api.common.dto.User;
import com.hallo.api.common.enums.UserEventType;
import com.hallo.api.common.enums.UserType;
import com.hallo.api.common.vo.CheckinSegment;
import com.hallo.api.components.ws.WsMessageSender;
import com.hallo.api.group.dto.request.CreateGroupCheckinRequest;
import com.hallo.api.group.dto.response.GroupCheckinDetailResponse;
import com.hallo.api.group.dto.response.GroupCheckinResponse;
import com.hallo.api.group.dto.response.GroupCheckinUserResponse;
import com.hallo.api.group.mapper.GroupCheckinMapper;
import com.hallo.api.group.mapper.GroupUserMapper;
import com.hallo.api.group.mapper.model.GroupCheckinModel;
import com.hallo.api.group.mapper.model.GroupCheckinRecordModel;
import com.hallo.api.group.mapper.model.GroupUserModel;
import com.hallo.api.group.mapper.parameter.GroupCheckinParameter;
import com.hallo.api.group.settle.GroupCheckinSettler;
import com.hallo.api.shared.mapper.model.GroupRepositoryModel;
import com.hallo.api.shared.mapper.model.MessageRepositoryModel;
import com.hallo.api.shared.repository.GroupMessageRepository;
import com.hallo.api.shared.repository.UserGroupRepository;
import com.hallo.api.user.dto.GroupMessageInfo;
import com.hallo.api.user.mapper.GroupMessageInfoMapper;
import com.hallo.fw.context.SecurityContext;
import com.hallo.fw.context.SpaceContext;
import com.hallo.fw.exception.BizException;
import com.hallo.fw.util.FWDate;
import com.hallo.fw.util.FWList;
import com.hallo.fw.util.TxUtil;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class GroupCheckinService {

  /** 签到状态：进行中 */
  private static final int STATUS_ACTIVE = 0;

  private final UserGroupRepository userGroupRepository;
  private final GroupUserMapper groupUserMapper;
  private final GroupCheckinMapper checkinMapper;
  private final GroupMessageRepository groupMessageRepository;
  private final GroupMessageInfoMapper groupMessageInfoMapper;
  private final WsMessageSender wsMessageSender;
  private final GroupCheckinSettler checkinSettler;

  /**
   * 发起群签到。
   *
   * <p>落库后向群广播一条签到卡片消息（含发起人本人），其余成员收到 CHECKIN_CREATED 事件刷新横幅；
   * 若设置了截止时间，则排定"截止前 1 小时自动提醒"与"截止自动结束"两个一次性定时任务。
   */
  @Transactional(rollbackFor = Exception.class)
  public GroupCheckinResponse createCheckin(String groupUid, CreateGroupCheckinRequest request) {
    String title = request.getTitle() == null ? null : request.getTitle().trim();
    if (title == null || title.isEmpty()) {
      BizException.throwException("签到标题不能为空");
    }
    if (title.length() > 100) {
      BizException.throwException("签到标题不能超过100字");
    }
    String description = normalize(request.getDescription(), 200);
    if (request.getDeadline() != null && request.getDeadline() <= System.currentTimeMillis()) {
      BizException.throwException("截止时间需晚于当前时间");
    }

    GroupRepositoryModel group = getGroup(groupUid);
    Long userId = SecurityContext.getUserId();
    assertGroupMember(group.getId(), userId);

    // 前端将 datetime-local 按浏览器本地时区转为 epoch 毫秒；此处按 JVM 默认时区还原为墙钟时间入库
    LocalDateTime deadline = toLocalDateTime(request.getDeadline());

    GroupCheckinModel checkin = new GroupCheckinModel();
    checkin.setGroupId(group.getId());
    checkin.setSpaceId(SpaceContext.requireSpaceId());
    checkin.setTitle(title);
    checkin.setDescription(description);
    checkin.setDeadline(deadline);
    checkin.setCreatedUserId(userId);
    checkin.setUpdatedUserId(userId);
    checkinMapper.add(checkin);

    List<GroupUserModel> members = groupUserMapper.getUsersByGroupId(group.getId(), SpaceContext.requireSpaceId());

    // 广播签到卡片消息（含发起人本人，经正常消息通道进入会话流）；其余成员据此刷新横幅
    broadcastCheckinMessage(group, checkin, members);
    Map<String, Object> payload = new HashMap<>();
    payload.put("eventType", UserEventType.CHECKIN_CREATED.name());
    payload.put("groupUid", group.getUid());
    payload.put("checkinId", checkin.getId());
    broadcastCheckinCreatedEvent(payload, group.getId(), userId, members);

    // 定时任务在事务提交后再排定，避免回滚后残留
    if (deadline != null) {
      TxUtil.runAfterCommit(() -> checkinSettler.scheduleDeadlineTasks(group.getUid(), checkin.getId(), deadline));
    }

    GroupCheckinModel created = FWList.first(checkinMapper.getCheckins(new GroupCheckinParameter()
        .setSpaceId(SpaceContext.requireSpaceId())
        .setId(checkin.getId())
        .setUserId(userId)));
    return toResponse(created, userId);
  }

  /**
   * 成员签到。幂等：已签过则直接返回，不重复广播事件。
   */
  @Transactional(rollbackFor = Exception.class)
  public void joinCheckin(String groupUid, Long checkinId) {
    GroupRepositoryModel group = getGroup(groupUid);
    Long userId = SecurityContext.getUserId();
    assertGroupMember(group.getId(), userId);
    GroupCheckinModel checkin = FWList.first(checkinMapper.getCheckins(new GroupCheckinParameter()
        .setSpaceId(SpaceContext.requireSpaceId())
        .setId(checkinId)
        .setUserId(userId)));
    if (checkin == null || !group.getId().equals(checkin.getGroupId())) {
      BizException.throwException("签到不存在");
    }
    if (checkin.getStatus() != null && checkin.getStatus() != STATUS_ACTIVE) {
      BizException.throwException("签到已结束");
    }
    if (checkinMapper.addRecord(checkinId, userId, SpaceContext.requireSpaceId()) == 0) {
      return;
    }
    // 重算签到计数并广播，让发起人与其他成员实时看到进度
    List<GroupCheckinRecordModel> users = checkinMapper.getUsersByCheckinId(group.getId(), checkinId,
        SpaceContext.requireSpaceId());
    Map<String, Object> payload = new HashMap<>();
    payload.put("eventType", UserEventType.CHECKIN_JOINED.name());
    payload.put("groupUid", group.getUid());
    payload.put("checkinId", checkinId);
    payload.put("joinerUserId", userId);
    payload.put("newCount", checkinSettler.countSigned(users));
    payload.put("totalCount", users.size());
    GroupCheckinRecordModel joiner = users.stream()
        .filter(u -> userId.equals(u.getUserId()))
        .findFirst()
        .orElse(null);
    if (joiner != null) {
      payload.put("joinerUid", joiner.getUid());
      payload.put("joinerNickname", joiner.getNickname());
      payload.put("joinerAvatar", joiner.getAvatar());
    }
    List<GroupUserModel> members = groupUserMapper.getUsersByGroupId(group.getId(), SpaceContext.requireSpaceId());
    checkinSettler.broadcastCheckinEvent(payload, null, members);
  }

  /**
   * 结束签到（仅发起人可操作）：写回卡片终态快照并广播 CHECKIN_CLOSED 事件。
   */
  @Transactional(rollbackFor = Exception.class)
  public void closeCheckin(String groupUid, Long checkinId) {
    GroupRepositoryModel group = getGroup(groupUid);
    Long userId = SecurityContext.getUserId();
    GroupCheckinModel checkin = FWList.first(checkinMapper.getCheckins(new GroupCheckinParameter()
        .setSpaceId(SpaceContext.requireSpaceId())
        .setId(checkinId)
        .setUserId(userId)));
    if (checkin == null || !group.getId().equals(checkin.getGroupId())) {
      BizException.throwException("签到不存在");
    }
    if (!Objects.equals(checkin.getCreatedUserId(), userId)) {
      BizException.throwException("只有发起人可以结束签到");
    }
    if (checkin.getStatus() != null && checkin.getStatus() != STATUS_ACTIVE) {
      return; // 已结束则幂等返回
    }
    checkinSettler.doClose(group, checkinId, userId);
  }

  /**
   * 催办未签到成员（仅发起人可操作）：由 HalloBot 发群消息 @ 未完成者。
   */
  @Transactional(rollbackFor = Exception.class)
  public void remindCheckin(String groupUid, Long checkinId) {
    GroupRepositoryModel group = getGroup(groupUid);
    Long userId = SecurityContext.getUserId();
    GroupCheckinModel checkin = FWList.first(checkinMapper.getCheckins(new GroupCheckinParameter()
        .setSpaceId(SpaceContext.requireSpaceId())
        .setId(checkinId)
        .setUserId(userId)));
    if (checkin == null || !group.getId().equals(checkin.getGroupId())) {
      BizException.throwException("签到不存在");
    }
    if (checkin.getStatus() != null && checkin.getStatus() != STATUS_ACTIVE) {
      BizException.throwException("签到已结束，无需催办");
    }
    if (!Objects.equals(checkin.getCreatedUserId(), userId)) {
      BizException.throwException("只有发起人可以催办");
    }
    checkinSettler.sendReminder(group, checkin, false);
  }

  /** 查询群内进行中的签到（供横幅与进行中列表使用） */
  public List<GroupCheckinResponse> getActiveCheckins(String groupUid) {
    GroupRepositoryModel group = getGroup(groupUid);
    Long userId = SecurityContext.getUserId();
    assertGroupMember(group.getId(), userId);
    return checkinMapper.getCheckins(new GroupCheckinParameter()
        .setSpaceId(SpaceContext.requireSpaceId())
        .setGroupId(group.getId())
        .setStatus(0)
        .setUserId(userId)).stream()
        .map(m -> toResponse(m, userId))
        .collect(Collectors.toList());
  }

  /** 分页查询群内全部签到（历史记录） */
  public List<GroupCheckinResponse> getCheckinHistory(String groupUid, int page, int size) {
    GroupRepositoryModel group = getGroup(groupUid);
    Long userId = SecurityContext.getUserId();
    assertGroupMember(group.getId(), userId);
    int safePage = page > 0 ? page : 1;
    int safeSize = size > 0 ? size : 10;
    int offset = (safePage - 1) * safeSize;
    return checkinMapper.getCheckins(new GroupCheckinParameter()
        .setSpaceId(SpaceContext.requireSpaceId())
        .setGroupId(group.getId())
        .setUserId(userId)
        .setOffset(offset)
        .setLimit(safeSize)).stream()
        .map(m -> toResponse(m, userId))
        .collect(Collectors.toList());
  }

  /** 查询单个签到详情（摘要 + 已签/未签成员名单） */
  public GroupCheckinDetailResponse getCheckinDetail(String groupUid, Long checkinId) {
    GroupRepositoryModel group = getGroup(groupUid);
    Long userId = SecurityContext.getUserId();
    assertGroupMember(group.getId(), userId);
    GroupCheckinModel checkin = FWList.first(checkinMapper.getCheckins(new GroupCheckinParameter()
        .setSpaceId(SpaceContext.requireSpaceId())
        .setId(checkinId)
        .setUserId(userId)));
    if (checkin == null || !group.getId().equals(checkin.getGroupId())) {
      BizException.throwException("签到不存在");
    }
    List<GroupCheckinRecordModel> users = checkinMapper.getUsersByCheckinId(group.getId(), checkinId,
        SpaceContext.requireSpaceId());
    boolean joined = users.stream()
        .anyMatch(u -> u.getUserId().equals(userId) && u.getCheckinTime() != null);
    // 结果已由 XML 排序：已签在前（按签到时间升序），未签在后（按用户 id 升序）
    List<GroupCheckinUserResponse> signedUsers = new ArrayList<>();
    List<GroupCheckinUserResponse> unsignedUsers = new ArrayList<>();
    for (GroupCheckinRecordModel u : users) {
      GroupCheckinUserResponse item = new GroupCheckinUserResponse();
      item.setUid(u.getUid());
      item.setNickname(u.getNickname());
      item.setAvatar(u.getAvatar());
      (u.getCheckinTime() == null ? unsignedUsers : signedUsers).add(item);
    }

    GroupCheckinDetailResponse resp = new GroupCheckinDetailResponse();
    resp.setId(checkin.getId());
    resp.setTitle(checkin.getTitle());
    resp.setDescription(checkin.getDescription());
    resp.setDeadline(FWDate.toEpochMs(checkin.getDeadline()));
    resp.setStatus(checkin.getStatus());
    resp.setCreatedUserUid(checkin.getCreatedUserUid());
    resp.setCreatedUserNickname(checkin.getCreatedUserNickname());
    resp.setCreatedUserAvatar(checkin.getCreatedUserAvatar());
    resp.setCompletedCount(signedUsers.size());
    resp.setTotalCount(users.size());
    resp.setJoined(joined);
    resp.setEditable(Objects.equals(checkin.getCreatedUserId(), userId));
    resp.setSignedUsers(signedUsers);
    resp.setUnsignedUsers(unsignedUsers);
    return resp;
  }

  // ==================== 私有方法 ====================

  /**
   * 向群消息流广播一条签到卡片消息（含发起人本人）。
   * 卡片上的实时计数以"当前群成员数"占位，具体进度由前端懒加载刷新。
   */
  private void broadcastCheckinMessage(GroupRepositoryModel group, GroupCheckinModel checkin,
      List<GroupUserModel> members) {
    GroupUserModel creator = members.stream()
        .filter(m -> m.getId().equals(checkin.getCreatedUserId()))
        .findFirst().orElse(null);
    if (creator == null) {
      return; // 发起人不在群成员列表中（理论上不会发生），放弃广播以避免署名错误
    }

    User fromUser = new User()
        .setId(creator.getId())
        .setUid(creator.getUid())
        .setNickname(creator.getNickname())
        .setAvatar(creator.getAvatar())
        .setType(UserType.USER);

    CheckinSegment segment = checkinSettler.buildSegment(checkin, null);
    segment.setCompletedCount(0);
    segment.setTotalCount(members.size());

    MessageRepositoryModel messageModel = new MessageRepositoryModel()
        .setFromId(creator.getId())
        .setToId(group.getId())
        .setContent(List.of(segment))
        .setStatus(0)
        .setRead(0)
        .setTimestamp(LocalDateTime.now())
        .setCreatedUserId(creator.getId())
        .setUpdatedUserId(creator.getId());
    groupMessageRepository.add(messageModel);

    // 将发起人的群消息已读游标推进到该卡片消息
    groupMessageRepository.addLastRead(group.getId(), creator.getId(), messageModel.getId());

    Message message = new Message();
    message.setId(messageModel.getId());
    message.setFrom(MessageUserRef.of(fromUser));
    message.setTo(MessageUserRef.of(group));
    message.setContent(List.of(segment));
    message.setStatus(0);
    message.setTimestamp(FWDate.toEpochMs(messageModel.getTimestamp()));

    List<String> memberUids = members.stream().map(GroupUserModel::getUid).collect(Collectors.toList());
    TxUtil.runAfterCommit(() -> wsMessageSender.sendMessageEvent(memberUids, message));
  }

  /**
   * 广播签到创建事件：额外携带每个成员的 checkinUnread（供联系人列表「群签到」红字提醒使用）。
   */
  private void broadcastCheckinCreatedEvent(Map<String, Object> payload, Long groupId, Long excludeUserId,
      List<GroupUserModel> members) {
    TxUtil.runAfterCommit(() -> {
      for (GroupUserModel user : members) {
        if (excludeUserId != null && user.getId().equals(excludeUserId)) {
          continue;
        }
        Map<String, Object> userPayload = new HashMap<>(payload);
        List<GroupMessageInfo> infos = groupMessageInfoMapper.getGroupMessageInfoList(user.getId(),
            List.of(groupId), user.getUid(), SpaceContext.requireSpaceId());
        GroupMessageInfo info = (infos == null || infos.isEmpty()) ? null : infos.get(0);
        userPayload.put("checkinUnread",
            info != null && info.getCheckinUnread() != null ? info.getCheckinUnread() : 0);
        wsMessageSender.sendUserEvent(user.getUid(), userPayload);
      }
    });
  }

  /** epoch 毫秒 → JVM 默认时区下的墙钟时间（用于入库与排定定时任务） */
  private LocalDateTime toLocalDateTime(Long epochMs) {
    return epochMs == null ? null : Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault()).toLocalDateTime();
  }

  /** 将签到模型转换为列表项响应 */
  private GroupCheckinResponse toResponse(GroupCheckinModel model, Long userId) {
    if (model == null) {
      return null;
    }
    GroupCheckinResponse resp = new GroupCheckinResponse();
    resp.setId(model.getId());
    resp.setTitle(model.getTitle());
    resp.setDescription(model.getDescription());
    resp.setDeadline(FWDate.toEpochMs(model.getDeadline()));
    resp.setStatus(model.getStatus());
    resp.setCreatedUserUid(model.getCreatedUserUid());
    resp.setCreatedUserNickname(model.getCreatedUserNickname());
    resp.setCreatedUserAvatar(model.getCreatedUserAvatar());
    resp.setCompletedCount(model.getCompletedCount());
    resp.setTotalCount(model.getTotalCount());
    resp.setJoined(model.getJoined() != null && model.getJoined() == 1);
    resp.setEditable(Objects.equals(model.getCreatedUserId(), userId));
    return resp;
  }

  /** 按 uid 查询群组，不存在则抛业务异常 */
  private GroupRepositoryModel getGroup(String groupUid) {
    GroupRepositoryModel group = checkinSettler.getGroupOrNull(groupUid);
    if (group == null) {
      BizException.throwException("指定群组不存在:{}", groupUid);
    }
    return group;
  }

  /** 校验登录用户是否为该群成员 */
  private void assertGroupMember(Long groupId, Long userId) {
    if (userGroupRepository.getRole(groupId, userId) == null) {
      BizException.throwException("您不是该群成员");
    }
  }

  /** 去除首尾空白；空串转 null；超长则抛业务异常 */
  private String normalize(String value, int maxLength) {
    if (value == null) {
      return null;
    }
    String trimmed = value.trim();
    if (trimmed.isEmpty()) {
      return null;
    }
    if (trimmed.length() > maxLength) {
      BizException.throwException("内容长度不能超过{}字", maxLength);
    }
    return trimmed;
  }
}
