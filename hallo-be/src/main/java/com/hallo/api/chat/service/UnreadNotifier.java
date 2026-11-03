package com.hallo.api.chat.service;

import java.util.HashMap;
import java.util.Map;

import org.springframework.stereotype.Service;

import com.hallo.api.common.dto.Message;
import com.hallo.api.common.dto.User;
import com.hallo.api.common.enums.MessageStatus;
import com.hallo.api.common.enums.UserEventType;
import com.hallo.api.components.ws.WsMessageSender;
import com.hallo.api.shared.mapper.model.UserGroupRepositoryModel;
import com.hallo.api.shared.mapper.parameter.UserGroupRepositoryParam;
import com.hallo.api.shared.repository.GroupMessageRepository;
import com.hallo.api.shared.repository.UserGroupRepository;
import com.hallo.api.shared.repository.UserMessageRepository;
import com.hallo.fw.config.websocket.SpaceTarget;
import com.hallo.fw.config.websocket.UserSessionRegistry;
import com.hallo.fw.context.SpaceContext;
import com.hallo.fw.context.UserCache;
import com.hallo.fw.util.FWLogUtil;

import lombok.RequiredArgsConstructor;

/**
 * 跨空间未读通知：只被 {@code chat} 层使用，故放在本层。
 *
 * <p>
 * 只依赖 shared 仓储与 fw 基础设施，不引用其它业务层的类。
 * 计数口径与 {@code LoginService} 的登录快照同一套 shared 仓储（单聊 + 群聊主会话）。
 * 决定“什么时候发、发什么”，传输走 {@link WsMessageSender} 原语。
 *
 * <p>
 * 正文推送按同空间过滤，收件人在其它空间的端收不到，这里补一条
 * {@code EVENTS/SPACE_UNREAD} 计数事件（{spaceUid, unread} 绝对值，无内容，不算串流）。
 * 计数前先用会话台账内存预筛：收件人没有消息空间之外的活跃会话（含离线）时直接跳过，
 * 避免为发不出去的事件白跑计数查询。
 */
@Service
@RequiredArgsConstructor
public class UnreadNotifier {
  private final WsMessageSender wsMessageSender;
  private final UserCache userCache;
  private final UserMessageRepository userMessageRepository;
  private final GroupMessageRepository groupMessageRepository;
  private final UserGroupRepository userGroupRepository;
  private final UserSessionRegistry sessionRegistry;

  /**
   * 新消息落库后调用：给收件人在其它空间的端补计数事件。
   *
   * <p>
   * 发送者回显与撤回不补；无空间上下文、收件人查不到、计数失败时静默跳过，不影响正文推送。
   */
  public void notifyRecipient(String recipientUid, Message message) {
    try {
      if (SpaceContext.current() == null || message == null || recipientUid == null) {
        return;
      }
      String senderUid = message.getFrom() != null ? message.getFrom().getUid() : null;
      if (senderUid != null && senderUid.equals(recipientUid)) {
        return;
      }
      // 撤回不增未读：撤回只改消息状态，不断未读游标，没必要惊动其它空间的端
      if (MessageStatus.RECALLED.getValue().equals(message.getStatus())) {
        return;
      }
      // 内存预筛：事件只发给消息空间之外的会话，没有这样的会话就不值得跑计数查询
      if (!sessionRegistry.hasSessionOutsideSpace(recipientUid, SpaceContext.requireSpaceId())) {
        return;
      }
      User recipient = userCache.getUser(recipientUid);
      if (recipient == null || recipient.getId() == null) {
        return;
      }
      int unread = sumUnreadForUser(recipient.getId());
      Map<String, Object> payload = new HashMap<>();
      payload.put("eventType", UserEventType.SPACE_UNREAD.name());
      payload.put("spaceUid", SpaceContext.current().spaceUid());
      payload.put("unread", unread);
      wsMessageSender.sendUserEvent(recipientUid, SpaceTarget.OTHER, payload);
    } catch (Exception e) {
      FWLogUtil.warn("跨空间未读通知跳过 userUid=%s err=%s", recipientUid, e.getMessage());
    }
  }

  /**
   * 汇总用户在当前空间各会话未读数（口径与会话列表一致），spaceId 取自 SpaceContext。
   */
  private int sumUnreadForUser(Long userId) {
    long total = userMessageRepository.countUnread(userId);
    UserGroupRepositoryParam param = new UserGroupRepositoryParam().setUserId(userId);
    for (UserGroupRepositoryModel membership : userGroupRepository.getUserGroupList(param)) {
      Long groupId = membership.getGroupId();
      Long lastRead = groupMessageRepository.getLastReadMessageId(groupId, userId);
      total += groupMessageRepository.countUnreadAfter(groupId, lastRead);
    }
    return total > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) total;
  }
}
