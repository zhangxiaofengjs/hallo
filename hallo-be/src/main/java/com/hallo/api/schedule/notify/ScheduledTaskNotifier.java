package com.hallo.api.schedule.notify;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Component;

import com.hallo.api.common.dto.Message;
import com.hallo.api.common.dto.MessageUserRef;
import com.hallo.api.common.dto.User;
import com.hallo.api.common.enums.MessageReadStatus;
import com.hallo.api.common.enums.MessageStatus;
import com.hallo.api.common.enums.UserType;
import com.hallo.api.common.vo.MarkdownSegment;
import com.hallo.api.common.vo.MessageSegment;
import com.hallo.api.components.ws.WsMessageSender;
import com.hallo.api.schedule.mapper.model.UserScheduledTaskModel;
import com.hallo.api.shared.mapper.model.GroupRepositoryModel;
import com.hallo.api.shared.mapper.model.MessageRepositoryModel;
import com.hallo.api.shared.repository.GroupMessageRepository;
import com.hallo.api.shared.repository.GroupRepository;
import com.hallo.api.shared.repository.UserGroupRepository;
import com.hallo.api.shared.repository.UserMessageRepository;
import com.hallo.fw.context.UserCache;
import com.hallo.fw.util.FWDate;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 计划任务的机器人消息：到点时以机器人身份发到任务的目标会话（私聊归属用户 / 群聊）并实时推送。
 *
 * @author zhangxiaofeng
 * @create 2026年10月19日
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ScheduledTaskNotifier {

  private final UserCache userCache;
  private final UserMessageRepository userMessageRepository;
  private final GroupMessageRepository groupMessageRepository;
  private final GroupRepository groupRepository;
  private final UserGroupRepository userGroupRepository;
  private final WsMessageSender wsMessageSender;

  /** 发到任务的目标会话：私聊归属用户 / 群聊（群被删时任务已清掉，这里只兜底跳过） */
  public void sendToTarget(UserScheduledTaskModel task) {
    User bot = userCache.requireHalloBot();
    // 提醒正文统一在这里拼：标题 + 用户填写的提醒内容（按 Markdown 渲染）
    List<MessageSegment> segments = segmentsOf("⏰ **提醒**\n\n---\n\n" + task.getRequirement() + "");
    if (UserType.GROUP.equals(task.getChatType())) {
      sendToGroup(task, segments, bot);
    } else {
      sendToUser(task.getOwnerId(), segments, bot);
    }
  }

  private void sendToGroup(UserScheduledTaskModel task, List<MessageSegment> segments, User bot) {
    GroupRepositoryModel group = groupRepository.getGroup(task.getTargetId());
    if (group == null) {
      log.warn("计划任务所属群不存在，跳过发送: taskId={}, groupId={}", task.getId(), task.getTargetId());
      return;
    }

    MessageRepositoryModel messageModel = newMessageModel(segments, bot, group.getId());
    groupMessageRepository.add(messageModel);
    // 机器人自己的已读位置跟着前进，避免它自己算未读
    groupMessageRepository.addLastRead(group.getId(), bot.getId(), messageModel.getId());

    Message message = toMessage(messageModel, segments, bot, MessageUserRef.of(group));
    List<String> memberUids = userGroupRepository.getGroupUserUids(group.getUid());
    for (String memberUid : memberUids) {
      if (!bot.getUid().equals(memberUid)) {
        wsMessageSender.sendMessageEvent(memberUid, message);
      }
    }
    log.info("计划任务消息已发到群: taskId={}, groupUid={}, messageId={}, 成员数={}", task.getId(),
        group.getUid(), messageModel.getId(), memberUids.size());
  }

  private void sendToUser(Long userId, List<MessageSegment> segments, User bot) {
    User target = userCache.getUser(userId);
    if (target == null) {
      log.warn("计划任务归属用户不存在，跳过发送: userId={}", userId);
      return;
    }

    MessageRepositoryModel messageModel = newMessageModel(segments, bot, target.getId());
    userMessageRepository.add(messageModel);
    Message message = toMessage(messageModel, segments, bot, MessageUserRef.of(target));
    wsMessageSender.sendMessageEvent(target.getUid(), message);
    log.info("计划任务消息已发送(私聊): toUid={}, messageId={}", target.getUid(), messageModel.getId());
  }

  private List<MessageSegment> segmentsOf(String text) {
    List<MessageSegment> segments = new ArrayList<>();
    segments.add(new MarkdownSegment(text));
    return segments;
  }

  private MessageRepositoryModel newMessageModel(List<MessageSegment> segments, User bot, Long toId) {
    return new MessageRepositoryModel()
        .setFromId(bot.getId())
        .setToId(toId)
        .setContent(segments)
        .setThreadId(null)
        .setStatus(MessageStatus.NORMAL.getValue())
        .setRead(MessageReadStatus.UNREAD.getValue())
        .setTimestamp(LocalDateTime.now())
        .setCreatedUserId(bot.getId())
        .setUpdatedUserId(bot.getId());
  }

  private Message toMessage(MessageRepositoryModel messageModel, List<MessageSegment> segments, User bot,
      MessageUserRef to) {
    Message message = new Message();
    message.setId(messageModel.getId());
    message.setFrom(MessageUserRef.of(bot));
    message.setTo(to);
    message.setContent(segments);
    message.setThreadId(null);
    message.setStatus(MessageStatus.NORMAL.getValue());
    message.setRead(MessageReadStatus.UNREAD.getValue());
    message.setTimestamp(FWDate.toEpochMs(messageModel.getTimestamp()));
    return message;
  }
}
