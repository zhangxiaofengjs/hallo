package com.hallo.api.chat.service;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;

import com.hallo.api.chat.dto.request.ChatMessage;
import com.hallo.api.chat.dto.request.ChatMessageRecallRequest;
import com.hallo.api.common.dto.Message;
import com.hallo.api.common.dto.MessageUserRef;
import com.hallo.api.common.dto.User;
import com.hallo.api.common.enums.ChatEventType;
import com.hallo.api.common.enums.MessageReadStatus;
import com.hallo.api.common.enums.MessageSegmentType;
import com.hallo.api.common.enums.MessageStatus;
import com.hallo.api.common.enums.UserEventType;
import com.hallo.api.common.enums.UserType;
import com.hallo.api.common.util.MessageSearchText;
import com.hallo.api.common.vo.MentionSegment;
import com.hallo.api.common.vo.MessageSegment;
import com.hallo.api.components.ai.AiBot;
import com.hallo.api.components.ws.WsMessageSender;
import com.hallo.api.shared.mapper.model.GroupRepositoryModel;
import com.hallo.api.shared.mapper.model.MessageRepositoryModel;
import com.hallo.api.shared.mapper.model.UserRepositoryModel;
import com.hallo.api.shared.mapper.parameter.GroupRepositoryParam;
import com.hallo.api.shared.mapper.parameter.UserGroupRepositoryParam;
import com.hallo.api.shared.repository.GroupMessageRepository;
import com.hallo.api.shared.repository.GroupRepository;
import com.hallo.api.shared.repository.UserGroupRepository;
import com.hallo.api.shared.repository.UserMessageRepository;
import com.hallo.api.shared.repository.UserRepository;
import com.hallo.api.thread.service.ThreadFollowService;
import com.hallo.fw.context.SpaceContext;
import com.hallo.fw.context.UserCache;
import com.hallo.fw.exception.BizException;
import com.hallo.fw.util.FWDate;
import com.hallo.fw.util.FWList;
import com.hallo.fw.util.FWLogUtil;

import lombok.RequiredArgsConstructor;

/**
 * 聊天业务服务
 *
 * @author shenshijia
 * @date 2026/07/30
 */
@Service
@RequiredArgsConstructor
public class ChatService {

  private final WsMessageSender wsMessageSender;
  private final UserCache userCache;

  private final UserMessageRepository userMessageRepository;
  private final GroupMessageRepository groupMessageRepository;

  private final GroupRepository groupRepository;
  private final UserGroupRepository userGroupRepository;
  private final UserRepository userRepository;

  private final ThreadFollowService threadFollowService;

  private final UnreadNotifier unreadNotifier;

  private final AiBot aiBot;

  /**
   * 发送消息
   *
   * @param message  消息
   * @param timeZone 客户端时区（IANA，STOMP 头带入）：AI 提示里的「现在是」按它算，空则用服务器时区
   */
  public void sendMessage(Message message, String timeZone) {
    try {
      doSendMessage(message, timeZone);
    } catch (Exception e) {
      String errorMessage = e instanceof BizException ? e.getMessage() : "消息发送失败";
      if (e instanceof BizException) {
        FWLogUtil.warn("消息发送失败: %s", errorMessage);
      } else {
        FWLogUtil.error("消息发送失败", e);
      }
      String userUid = message != null && message.getFrom() != null
          ? message.getFrom().getUid()
          : null;
      if (userUid == null || userUid.isBlank()) {
        return;
      }
      Map<String, Object> payload = new HashMap<>();
      payload.put("eventType", UserEventType.SEND_FAILED.name());
      payload.put("message", errorMessage);
      if (message.getUid() != null) {
        payload.put("uid", message.getUid());
      }
      wsMessageSender.sendUserEvent(userUid, payload);
    }
  }

  private void doSendMessage(Message message, String timeZone) {
    // 发送端只上送 id/uid/type，昵称/头像由后端按缓存/DB 补齐（不信任前端值）
    if (message.getFrom() != null) {
      User sender = userCache.getUser(message.getFrom().getUid());
      if (sender != null) {
        message.setFrom(MessageUserRef.of(sender));
      }
    }
    if (message.getTo() != null && message.getTo().getType() == UserType.GROUP) {
      GroupRepositoryModel group = groupRepository.getGroup(message.getTo().getId());
      if (group != null) {
        message.setTo(MessageUserRef.of(group));
      }
    }

    if (message.getThreadId() != null) {
      MessageRepositoryModel root = message.getTo().getType() == UserType.GROUP
          ? groupMessageRepository.getMessageById(message.getThreadId())
          : userMessageRepository.getMessageById(message.getThreadId());
      if (root != null && MessageStatus.RECALLED.getValue().equals(root.getStatus())) {
        BizException.throwException("根消息已撤回，无法回复");
      }
    }

    // 保存消息到数据库
    save(message);

    // AI 回复放推送分支前：消息列回复也能触发；先同步预判（纯内存），空间提前取出（@Async 线程无 ThreadLocal）
    if (aiBot.involvesBot(message)) {
      aiBot.triggerReply(message, SpaceContext.current(), timeZone);
    }

    // 发送给自己（更新消息ID，更新状态）
    wsMessageSender.sendMessageEvent(message.getFrom().getUid(), message);

    // 消息列回复（非广播）：推送给会话全体成员（群聊全群 / 单聊对端，排除发送者）。
    // 会话内每个人都需要收到回复以更新主消息上的回复数；是否弹通知/亮红点由接收端
    // 按消息副本上的 follow 标记（是否关注）与自身浏览状态自决
    boolean isReply = message.getThreadId() != null;
    if (isReply && !Boolean.TRUE.equals(message.getBroadcast())) {
      pushThreadReply(message);
      return;
    }

    // 根消息 / 广播回复：发送给整个会话（群聊全群成员 / 单聊对端）
    if (message.getTo().getType() == UserType.GROUP) {
      String groupUid = message.getTo().getUid();
      List<String> userUids = userGroupRepository.getGroupUserUids(groupUid);
      for (String userUid : userUids) {
        // 不重复发给自己
        if (!userUid.equals(message.getFrom().getUid())) {
          wsMessageSender.sendMessageEvent(userUid, message);
          unreadNotifier.notifyRecipient(userUid, message);
        }
      }
    } else {
      // 单聊：发送给对方
      wsMessageSender.sendMessageEvent(message.getTo().getUid(), message);
      unreadNotifier.notifyRecipient(message.getTo().getUid(), message);
    }
  }

  /**
   * 消息列回复（非广播）的推送：会话全体成员（群聊全群成员 / 单聊对端，排除发送者本人）。
   * 关注者集合只用于给各接收者的消息副本打 follow 标记（关注才弹桌面通知），不参与受众筛选。
   */
  private void pushThreadReply(Message message) {
    String chatType = message.getTo().getType().name();
    Set<Long> followerIds = new HashSet<>(
        threadFollowService.getFollowerUserIds(chatType, message.getThreadId()));
    List<UserRepositoryModel> recipients = collectConversationMembers(message);
    for (UserRepositoryModel user : recipients) {
      if (user.getId().equals(message.getFrom().getId())) {
        continue;
      }
      Message copy = copyMessage(message);
      copy.setFollow(followerIds.contains(user.getId()));
      wsMessageSender.sendMessageEvent(user.getUid(), copy);
      unreadNotifier.notifyRecipient(user.getUid(), copy);
    }
  }

  /** 会话成员（群聊全群成员 / 单聊对端），用于回复推送受众 */
  private List<UserRepositoryModel> collectConversationMembers(Message message) {
    if (message.getTo().getType() == UserType.GROUP) {
      // 调用方只使用 id/uid，直接由成员关系模型构造，省去一次用户表查询
      UserGroupRepositoryParam ugParam = new UserGroupRepositoryParam();
      ugParam.setGroupId(message.getTo().getId());
      return userGroupRepository.getUserGroupList(ugParam).stream()
          .map(m -> {
            UserRepositoryModel member = new UserRepositoryModel();
            member.setId(m.getUserId());
            member.setUid(m.getUserUid());
            return member;
          })
          .collect(Collectors.toList());
    }
    UserRepositoryModel peer = userRepository.getUserByUid(message.getTo().getUid());
    return peer != null ? List.of(peer) : Collections.emptyList();
  }

  /** 浅拷贝消息：各接收者的 follow 标记互不干扰（发送者回显与历史消息不带 follow） */
  private Message copyMessage(Message source) {
    Message copy = new Message();
    copy.setId(source.getId());
    copy.setUid(source.getUid());
    copy.setFrom(source.getFrom());
    copy.setTo(source.getTo());
    copy.setContent(source.getContent());
    copy.setThreadId(source.getThreadId());
    copy.setBroadcast(source.getBroadcast());
    copy.setStatus(source.getStatus());
    copy.setRead(source.getRead());
    copy.setTimestamp(source.getTimestamp());
    copy.setReplyCount(source.getReplyCount());
    copy.setThreadParticipants(source.getThreadParticipants());
    return copy;
  }

  /**
   * 处理消息已读通知
   *
   * @param chatMessage
   */
  public void markAsRead(ChatMessage chatMessage) {
    try {
      if (chatMessage.getType() != ChatEventType.READ) {
        return;
      }
      if (UserType.USER.getValue().equals(chatMessage.getTargetType())) {
        // 单聊
        markUserMessageAsRead(chatMessage.getFromId(), chatMessage.getToId());
      } else {
        // 群聊
        if (chatMessage.getLastReadMessageId() != null && chatMessage.getLastReadMessageId() > 0) {
          markGroupMessageAsRead(chatMessage.getFromId(), chatMessage.getToId(),
              chatMessage.getLastReadMessageId());
        } else {
          markGroupMessageAsRead(chatMessage.getFromId(), chatMessage.getToId());
        }
      }
    } catch (Exception e) {
      FWLogUtil.error("已读回执处理失败", e);
    }
  }

  // ==================== 消息保存 ====================

  /**
   * 保存消息（持久化前从文件表查 url 写入 segment，存入 JSON）
   *
   * @param message
   */
  public void save(Message message) {
    List<MessageSegment> segments = message.getContent();
    if (FWList.isEmpty(segments)) {
      segments = FWList.create();
    }

    MessageRepositoryModel m = new MessageRepositoryModel()
        .setFromId(message.getFrom().getId())
        .setToId(message.getTo().getId())
        .setContent(segments)
        .setSearchText(MessageSearchText.build(segments))
        .setThreadId(message.getThreadId())
        .setStatus(message.getStatus() != null ? message.getStatus() : 0)
        .setRead(MessageReadStatus.UNREAD.getValue())
        .setTimestamp(LocalDateTime.now())
        .setCreatedUserId(message.getFrom().getId())
        .setUpdatedUserId(message.getFrom().getId());
    if (message.getTo().getType() == UserType.GROUP) {
      groupMessageRepository.add(m);
      // 发送者自己默认已读
      groupMessageRepository.addLastRead(m.getToId(), m.getFromId(), m.getId());
    } else {
      userMessageRepository.add(m);
    }
    // 自动关注：仅当发送回复时，回复者、被回复者（根消息作者）、被 @ 的人、以及 @所有人 时的
    // 会话全体成员都关注所属消息列。私聊对端也必须关注：对方回复自己的根消息时，
    // 回复者与根作者相同，不能因 Set 去重把当前会话另一端漏掉。
    if (message.getThreadId() != null) {
      Long threadId = message.getThreadId();
      String chatType = message.getTo().getType().name();
      Set<Long> followTargets = new HashSet<>();
      followTargets.add(m.getFromId()); // 回复者
      if (message.getTo().getType() == UserType.USER) {
        followTargets.add(m.getToId()); // 私聊对端
      }
      MessageRepositoryModel rootMsg = message.getTo().getType() == UserType.GROUP
          ? groupMessageRepository.getMessageById(threadId)
          : userMessageRepository.getMessageById(threadId);
      if (rootMsg != null) {
        followTargets.add(rootMsg.getFromId()); // 被回复者（根消息作者）
      }
      // @所有人：会话全体成员都关注（持久订阅，后续该消息列回复都会通知全员），
      // 全员已覆盖被 @ 的人，无需再逐个循环
      boolean mentionsAll = segments.stream()
          .anyMatch(seg -> seg.getType() == MessageSegmentType.MENTION_ALL);
      if (mentionsAll) {
        for (UserRepositoryModel member : collectConversationMembers(message)) {
          followTargets.add(member.getId());
        }
      } else {
        // 被 @ 的人逐个关注
        for (MessageSegment seg : segments) {
          if (seg instanceof MentionSegment) {
            String uid = ((MentionSegment) seg).getUserUid();
            if (uid != null && !uid.isEmpty()) {
              UserRepositoryModel mentioned = userRepository.getUserByUid(uid);
              if (mentioned != null) {
                followTargets.add(mentioned.getId());
              }
            }
          }
        }
      }
      for (Long userId : followTargets) {
        threadFollowService.autoFollowOnSend(userId, chatType, threadId);
      }
    }
    // 更新消息ID，并用服务器时间覆盖前端时间戳
    message.setId(m.getId());
    message.setTimestamp(FWDate.toEpochMs(m.getTimestamp()));
  }

  // ==================== 已读标记 ====================

  /**
   * 标记单聊消息已读
   *
   * @param fromUid
   * @param toUid
   */
  public void markUserMessageAsRead(String fromUid, String toUid) {
    if (fromUid == null || toUid == null) {
      return;
    }

    UserRepositoryModel fromUser = userRepository.getUserByUid(fromUid);
    if (fromUser == null) {
      BizException.throwException("指定用户不存在:{}", fromUid);
    }

    UserRepositoryModel toUser = userRepository.getUserByUid(toUid);
    if (toUser == null) {
      BizException.throwException("指定用户不存在:{}", toUid);
    }

    userMessageRepository.updateRead(fromUser.getId(), toUser.getId(), MessageReadStatus.READ.getValue());
  }

  /**
   * 标记群聊消息已读（标记到最新消息）
   *
   * @param groupUid
   * @param userUid
   */
  public void markGroupMessageAsRead(String groupUid, String userUid) {
    if (groupUid == null || userUid == null) {
      return;
    }

    GroupRepositoryParam groupParam = new GroupRepositoryParam();
    groupParam.setUid(groupUid);
    List<GroupRepositoryModel> groupList = groupRepository.getGroupList(groupParam);
    if (FWList.isEmpty(groupList)) {
      BizException.throwException("指定群组不存在:{}", groupUid);
    }

    Long maxMessageId = groupMessageRepository.getMaxMessageId(groupList.get(0).getId());
    if (maxMessageId != null && maxMessageId > 0) {
      markGroupMessageAsRead(groupUid, userUid, maxMessageId);
    }
  }

  /**
   * 更新用户在某群聊中的最后已读消息
   *
   * @param groupUid
   * @param userUid
   * @param lastReadMessageId
   */
  public void markGroupMessageAsRead(String groupUid, String userUid, Long lastReadMessageId) {
    if (groupUid == null || userUid == null || lastReadMessageId == null) {
      return;
    }

    GroupRepositoryParam groupParam = new GroupRepositoryParam();
    groupParam.setUid(groupUid);
    List<GroupRepositoryModel> groupList = groupRepository.getGroupList(groupParam);
    if (FWList.isEmpty(groupList)) {
      BizException.throwException("指定群组不存在:{}", groupUid);
    }

    UserRepositoryModel user = userRepository.getUserByUid(userUid);
    if (user == null) {
      BizException.throwException("指定用户不存在:{}", userUid);
    }

    groupMessageRepository.addLastRead(groupList.get(0).getId(), user.getId(), lastReadMessageId);
  }

  /**
   * 撤回消息（仅发送者本人可撤回）并推送撤回通知：
   * 发送者回显、群聊推送全群成员（排除发送者）、单聊推送对方；
   * 撤回失败时向操作者推送 RECALL_FAILED 事件
   *
   * @param request          撤回请求
   * @param authenticatedUid JWT 认证用户 uid
   */
  public void recallMessage(ChatMessageRecallRequest request, String authenticatedUid) {
    try {
      // 按 messageId + type 反查原始消息（用户/群消息表各自独立自增 id 会碰撞，必须带 type 区分）
      MessageRepositoryModel origin = request.getType() == UserType.GROUP
          ? groupMessageRepository.getMessageById(request.getMessageId())
          : userMessageRepository.getMessageById(request.getMessageId());
      if (origin == null) {
        BizException.throwException("消息不存在:{}", request.getMessageId());
      }

      // 撤回时间窗口：仅允许撤回 1 小时内发送的消息（与前端 RECALL_WINDOW_MS 一致）
      if (Duration.between(origin.getTimestamp(), LocalDateTime.now())
          .compareTo(Duration.ofHours(1)) >= 0) {
        BizException.throwException("消息已超过撤回时间窗口");
      }

      // 反查发送者，并校验请求者（JWT 认证用户）就是发送者本人
      UserRepositoryModel sender = userRepository.getUserById(origin.getFromId());
      if (sender == null) {
        BizException.throwException("发送者不存在:{}", origin.getFromId());
      }
      if (!sender.getUid().equals(authenticatedUid)) {
        BizException.throwException("无权撤回该消息");
      }

      // 撤回消息列回复时，通知消息带上 threadId（消息列上下文）；撤回不改动未读，
      // 也不实时调整前台回复数（刷新后由服务端计数 c_status=0 口径校准）
      if (origin.getThreadId() == null) {
        boolean hasActiveReplies = request.getType() == UserType.GROUP
            ? groupMessageRepository.hasActiveReplies(origin.getId())
            : userMessageRepository.hasActiveReplies(origin.getId());
        if (hasActiveReplies) {
          BizException.throwException("已被回复过的根消息不支持撤回");
        }
      }

      int affected = request.getType() == UserType.GROUP
          ? groupMessageRepository.updateStatus(request.getMessageId(), MessageStatus.RECALLED.getValue())
          : userMessageRepository.updateStatus(request.getMessageId(), MessageStatus.RECALLED.getValue());
      if (affected == 0) {
        BizException.throwException("撤回失败：消息不存在或非本人发送");
      }

      if (origin.getThreadId() == null) {
        threadFollowService.deleteByThread(request.getType().name(), origin.getId());
      }

      // 反查对方（单聊为对方用户，群聊为群）
      String peerUid;
      String peerNickname = null;
      String avastar = null;
      if (request.getType() == UserType.GROUP) {
        GroupRepositoryModel group = groupRepository.getGroup(origin.getToId());
        if (group == null) {
          BizException.throwException("群组不存在:{}", origin.getToId());
        }
        peerUid = group.getUid();
        peerNickname = group.getName();
        avastar = group.getAvatar();
      } else {
        UserRepositoryModel peer = userRepository.getUserById(origin.getToId());
        if (peer == null) {
          BizException.throwException("接收者不存在:{}", origin.getToId());
        }
        peerUid = peer.getUid();
        peerNickname = peer.getNickname();
        avastar = peer.getAvatar();
      }

      // 构造通知消息，用于 WebSocket 推送给双方
      Message recalled = new Message();
      recalled.setId(request.getMessageId());
      recalled.setStatus(MessageStatus.RECALLED.getValue());
      recalled.setFrom(new MessageUserRef()
          .setId(sender.getId())
          .setUid(sender.getUid())
          .setNickname(sender.getNickname())
          .setAvatar(sender.getAvatar())
          .setType(UserType.USER));
      recalled.setTo(new MessageUserRef()
          .setUid(peerUid)
          .setType(request.getType())
          .setNickname(peerNickname)
          .setAvatar(avastar));
      if (origin.getThreadId() != null) {
        recalled.setThreadId(origin.getThreadId());
      }

      // 推送撤回通知给发送者
      wsMessageSender.sendMessageEvent(recalled.getFrom().getUid(), recalled);

      // 群聊：推送给所有群成员
      if (request.getType() == UserType.GROUP) {
        List<String> userUids = userGroupRepository.getGroupUserUids(recalled.getTo().getUid());
        for (String userUid : userUids) {
          if (!userUid.equals(recalled.getFrom().getUid())) {
            wsMessageSender.sendMessageEvent(userUid, recalled);
          }
        }
      } else {
        // 单聊：推送给对方
        wsMessageSender.sendMessageEvent(recalled.getTo().getUid(), recalled);
      }
    } catch (Exception e) {
      String errorMessage = e instanceof BizException ? e.getMessage() : "撤回失败";
      if (e instanceof BizException) {
        FWLogUtil.warn("撤回消息失败: %s", errorMessage);
      } else {
        FWLogUtil.error("撤回消息失败", e);
      }
      Map<String, Object> payload = new HashMap<>();
      payload.put("eventType", UserEventType.RECALL_FAILED.name());
      payload.put("message", errorMessage);
      if (request != null && request.getMessageId() != null) {
        payload.put("messageId", request.getMessageId());
      }
      wsMessageSender.sendUserEvent(authenticatedUid, payload);
    }
  }

}
