package com.hallo.api.components.bot;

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
 * hallobot 消息发送：以系统机器人身份把一条消息落库到私聊/群聊并实时推送。
 *
 * <p>
 * 只负责“以 hallobot 名义发消息”这一层，不关心业务场景；具体场景（计划任务提醒、空间配额
 * 告警等）由各自的 Notifier 组装文案并选择目标，再调用 {@link #send(UserType, Long, String)}。
 *
 * @author zhangxiaofeng
 * @create 2026年10月19日
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class HalloBotMessageSender {

  private final UserCache userCache;
  private final UserMessageRepository userMessageRepository;
  private final GroupMessageRepository groupMessageRepository;
  private final GroupRepository groupRepository;
  private final UserGroupRepository userGroupRepository;
  private final WsMessageSender wsMessageSender;

  /**
   * 按会话类型投递一条纯文本消息（按 Markdown 渲染）。
   *
   * <p>
   * 私聊调用方需提供空间上下文（{@code SpaceContext}）：消息按空间隔离，
   * {@link UserMessageRepository#add} 依赖当前空间。
   *
   * @param chatType 会话类型：{@link UserType#USER} 私聊、{@link UserType#GROUP} 群聊
   * @param targetId 私聊为接收人用户主键，群聊为群主键
   * @param markdown 消息正文（按 Markdown 渲染）
   */
  public void send(UserType chatType, Long targetId, String markdown) {
    send(chatType, targetId, segmentsOf(markdown), null);
  }

  /**
   * 按会话类型投递一条已有消息的内容（富文本片段，如 @ 提及）。
   *
   * <p>
   * 只取 {@link Message#getContent()}；from/to/id/timestamp 等由本类以 hallobot 身份重新生成，
   * 目标仍由调用方通过 {@code chatType} + {@code targetId} 指定。
   *
   * @param chatType 会话类型：{@link UserType#USER} 私聊、{@link UserType#GROUP} 群聊
   * @param targetId 私聊为接收人用户主键，群聊为群主键
   * @param message 内容来源，为空或其内容为空时跳过
   */
  public void send(UserType chatType, Long targetId, Message message) {
    send(chatType, targetId, message == null ? null : message.getContent(),
        message == null ? null : message.getThreadId());
  }

  private void send(UserType chatType, Long targetId, List<MessageSegment> segments, Long threadId) {
    if (targetId == null || segments == null || segments.isEmpty()) {
      log.warn("hallobot 消息缺少目标或内容，跳过发送: chatType={}, targetId={}", chatType, targetId);
      return;
    }
    if (UserType.GROUP.equals(chatType)) {
      sendToGroup(targetId, segments, threadId);
    } else if (UserType.USER.equals(chatType)) {
      sendToUser(targetId, segments, threadId);
    } else {
      log.warn("hallobot 消息会话类型不支持，跳过发送: chatType={}, targetId={}", chatType, targetId);
    }
  }

  private void sendToUser(Long userId, List<MessageSegment> segments, Long threadId) {
    User bot = userCache.requireHalloBot();
    User target = userCache.getUser(userId);
    if (target == null) {
      log.warn("hallobot 私聊接收人不存在，跳过发送: userId={}", userId);
      return;
    }

    MessageRepositoryModel messageModel = newMessageModel(segments, bot, target.getId(), threadId);
    userMessageRepository.add(messageModel);
    Message message = toMessage(messageModel, segments, bot, MessageUserRef.of(target), threadId);
    wsMessageSender.sendMessageEvent(target.getUid(), message);
    log.info("hallobot 私聊消息已发送: toUid={}, messageId={}", target.getUid(), messageModel.getId());
  }

  private void sendToGroup(Long groupId, List<MessageSegment> segments, Long threadId) {
    GroupRepositoryModel group = groupRepository.getGroup(groupId);
    if (group == null) {
      log.warn("hallobot 消息所属群不存在，跳过发送: groupId={}", groupId);
      return;
    }
    User bot = userCache.requireHalloBot();

    MessageRepositoryModel messageModel = newMessageModel(segments, bot, group.getId(), threadId);
    groupMessageRepository.add(messageModel);
    // 机器人自己的已读位置跟着前进，避免它自己算未读
    groupMessageRepository.addLastRead(group.getId(), bot.getId(), messageModel.getId());

    Message message = toMessage(messageModel, segments, bot, MessageUserRef.of(group), threadId);
    List<String> memberUids = userGroupRepository.getGroupUserUids(group.getUid());
    for (String memberUid : memberUids) {
      if (!bot.getUid().equals(memberUid)) {
        wsMessageSender.sendMessageEvent(memberUid, message);
      }
    }
    log.info("hallobot 群消息已发送: groupUid={}, messageId={}, 成员数={}", group.getUid(),
        messageModel.getId(), memberUids.size());
  }

  private List<MessageSegment> segmentsOf(String text) {
    List<MessageSegment> segments = new ArrayList<>();
    segments.add(new MarkdownSegment(text));
    return segments;
  }

  private MessageRepositoryModel newMessageModel(List<MessageSegment> segments, User bot, Long toId,
      Long threadId) {
    return new MessageRepositoryModel()
        .setFromId(bot.getId())
        .setToId(toId)
        .setContent(segments)
        .setThreadId(threadId)
        .setStatus(MessageStatus.NORMAL.getValue())
        .setRead(MessageReadStatus.UNREAD.getValue())
        .setTimestamp(LocalDateTime.now())
        .setCreatedUserId(bot.getId())
        .setUpdatedUserId(bot.getId());
  }

  private Message toMessage(MessageRepositoryModel messageModel, List<MessageSegment> segments, User bot,
      MessageUserRef to, Long threadId) {
    Message message = new Message();
    message.setId(messageModel.getId());
    message.setFrom(MessageUserRef.of(bot));
    message.setTo(to);
    message.setContent(segments);
    message.setThreadId(threadId);
    message.setStatus(MessageStatus.NORMAL.getValue());
    message.setRead(MessageReadStatus.UNREAD.getValue());
    message.setTimestamp(FWDate.toEpochMs(messageModel.getTimestamp()));
    return message;
  }
}
