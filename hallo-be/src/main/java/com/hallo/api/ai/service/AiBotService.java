package com.hallo.api.ai.service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import reactor.core.publisher.Flux;

import com.hallo.api.common.enums.EventType;

import com.hallo.api.ai.client.AiChatClientFactory;
import com.hallo.api.ai.tool.AiToolCallback;
import com.hallo.fw.config.system.AiConfig;
import com.hallo.api.common.dto.Message;
import com.hallo.api.common.dto.MessageUserRef;
import com.hallo.api.common.dto.User;
import com.hallo.api.common.enums.MessageReadStatus;
import com.hallo.api.common.enums.MessageStatus;
import com.hallo.api.common.enums.UserType;
import com.hallo.api.common.vo.MarkdownSegment;
import com.hallo.api.common.vo.MentionSegment;
import com.hallo.api.common.vo.MessageSegment;
import com.hallo.api.components.ws.WsMessageSender;
import com.hallo.api.shared.mapper.model.GroupRepositoryModel;
import com.hallo.api.shared.mapper.model.MessageRepositoryModel;
import com.hallo.api.shared.mapper.model.UserGroupRepositoryModel;
import com.hallo.api.shared.mapper.model.UserRepositoryModel;
import com.hallo.api.shared.mapper.parameter.GroupRepositoryParam;
import com.hallo.api.shared.repository.GroupMessageRepository;
import com.hallo.api.shared.repository.GroupRepository;
import com.hallo.api.shared.repository.UserGroupRepository;
import com.hallo.api.shared.repository.UserMessageRepository;
import com.hallo.api.shared.repository.UserRepository;
import com.hallo.fw.context.OnlineUserContext;
import com.hallo.fw.util.FWDate;
import com.hallo.fw.util.FWLogUtil;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class AiBotService {

  public static final String FALLBACK_REPLY = "抱歉，我暂时处理不了，请稍后再试。";

  private final AiConfig aiConfig;
  private final AiChatClientFactory aiChatClientFactory;
  private final AiContextBuilder aiContextBuilder;
  private final UserRepository userRepository;
  private final GroupRepository groupRepository;
  private final UserGroupRepository userGroupRepository;
  private final UserMessageRepository userMessageRepository;
  private final GroupMessageRepository groupMessageRepository;
  private final WsMessageSender wsMessageSender;
  private final OnlineUserContext onlineUserContext;

  private final ConcurrentHashMap<String, Object> conversationLocks = new ConcurrentHashMap<>();

  @Async("aiExecutor")
  public void triggerReplyAsync(Message message) {
    handleMessage(message);
  }

  /**
   * 快速预判消息是否涉及机器人（同步、纯内存，无 DB 查询）：
   * 发送者非机器人，且单聊收件人是机器人 / 群聊消息 @ 了机器人。
   * 机器人账号未初始化时返回 false。群成员资格等重判断留在异步路径内。
   */
  public boolean involvesBot(Message message) {
    if (message == null || message.getFrom() == null || message.getTo() == null
        || message.getFrom().getUid() == null) {
      return false;
    }
    User bot = onlineUserContext.getHalloBotOrNull();
    if (bot == null || bot.getId() == null || bot.getUid() == null
        || message.getFrom().getUid().equals(bot.getUid())) {
      return false;
    }
    if (message.getTo().getType() == UserType.GROUP) {
      return hasMentionOfBot(message, bot);
    }
    return bot.getUid().equals(message.getTo().getUid());
  }

  public void handleMessage(Message message) {
    if (!aiConfig.isEnabled() || message == null || !involvesBot(message)) {
      return;
    }

    try {
      User bot = onlineUserContext.getHalloBot();
      UserType chatType;
      Long peerId;
      GroupRepositoryModel group = null;
      List<Long> memberUserIds = null;
      String conversationKey;
      if (message.getTo().getType() == UserType.GROUP) {
        GroupRepositoryParam groupParam = new GroupRepositoryParam();
        groupParam.setUid(message.getTo().getUid());
        List<GroupRepositoryModel> groupList = groupRepository.getGroupList(groupParam);
        if (groupList.isEmpty()) {
          return;
        }
        group = groupList.get(0);
        memberUserIds = userGroupRepository.getUserGroupList(group.getId()).stream()
            .map(UserGroupRepositoryModel::getUserId).collect(Collectors.toList());
        if (!memberUserIds.contains(bot.getId())) {
          return;
        }
        chatType = UserType.GROUP;
        peerId = group.getId();
        conversationKey = "group:" + peerId;
      } else {
        chatType = UserType.USER;
        peerId = message.getFrom().getId();
        conversationKey = "user:" + peerId;
      }

      Object lock = conversationLocks.computeIfAbsent(conversationKey, k -> new Object());
      synchronized (lock) {
        doReply(chatType, peerId, group, memberUserIds, bot, message);
      }
    } catch (Exception e) {
      FWLogUtil.warn("AI 机器人回复异常，已跳过");
      FWLogUtil.error(e);
    }
  }

  private void doReply(UserType chatType, Long peerId, GroupRepositoryModel group,
      List<Long> memberUserIds, User bot, Message trigger) {
    ChatClient client = aiChatClientFactory.getChatClient();
    if (client == null) {
      return;
    }
    List<org.springframework.ai.chat.messages.Message> context = aiContextBuilder.build(chatType, peerId,
        bot.getId(), trigger.getFrom().getId(), trigger.getFrom().getUid(),
        aiConfig.getMaxContextMessages(), aiConfig.getSystemPrompt());
    if (context == null || context.isEmpty()) {
      return;
    }

    Map<String, Object> toolCtx = buildToolContext(trigger.getFrom().getId());
    List<MessageSegment> segments = buildReply(chatType, trigger, bot, client, context, toolCtx);
    if (segments == null) {
      return;
    }

    MessageRepositoryModel model = new MessageRepositoryModel()
        .setFromId(bot.getId())
        .setToId(peerId)
        .setContent(segments)
        .setStatus(MessageStatus.NORMAL.getValue())
        .setThreadId(null)
        .setRead(MessageReadStatus.UNREAD.getValue())
        .setTimestamp(LocalDateTime.now())
        .setCreatedUserId(bot.getId())
        .setUpdatedUserId(bot.getId());

    Message reply = new Message();
    reply.setFrom(MessageUserRef.of(bot));
    reply.setTo(chatType == UserType.GROUP
        ? MessageUserRef.of(group)
        : MessageUserRef.of(userRepository.getUserById(peerId)));
    reply.setContent(segments);
    reply.setThreadId(null);
    reply.setStatus(MessageStatus.NORMAL.getValue());
    reply.setRead(MessageReadStatus.UNREAD.getValue());

    if (chatType == UserType.GROUP) {
      groupMessageRepository.add(model);
      reply.setId(model.getId());
      reply.setTimestamp(FWDate.toEpochMs(model.getTimestamp()));
      // 推送给群全体成员（排除机器人自身，避免回声）
      List<String> memberUids = memberUserIds == null || memberUserIds.isEmpty()
          ? Collections.emptyList()
          : userRepository.getUserListByIds(memberUserIds).stream()
              .filter(u -> !bot.getUid().equals(u.getUid()))
              .map(UserRepositoryModel::getUid).collect(Collectors.toList());
      wsMessageSender.sendMessageToUsers(memberUids, reply);
    } else {
      userMessageRepository.add(model);
      reply.setId(model.getId());
      reply.setTimestamp(FWDate.toEpochMs(model.getTimestamp()));
      wsMessageSender.sendMessageToUser(trigger.getFrom().getUid(), reply);
    }
  }

  /**
   * 构建 AI 工具调用上下文：从触发用户的资料取邮箱，随 ChatClient 的 toolContext
   * 传给工具回调，供 ${__CURRENT_USER_MAIL__} 等保留占位符使用。
   */
  private Map<String, Object> buildToolContext(Long triggerUserId) {
    String mail = null;
    try {
      UserRepositoryModel user = triggerUserId == null ? null : userRepository.getUserById(triggerUserId);
      if (user != null) {
        mail = user.getMail();
      }
    } catch (Exception e) {
      FWLogUtil.warn("构建 AI 工具上下文失败: " + e.getMessage());
    }
    return Map.of(AiToolCallback.CTX_USER_MAIL, mail == null ? "" : mail);
  }

  /**
   * 流式调用大模型并组装最终消息片段；结束时通过 events 频道推送 STREAM_END。
   * 流式期间产生的预览片段只推送给触发者本人，不落库；全部生成完再一次性落库。
   * 返回 null 表示无可回复内容（上下文为空时）。
   */
  private List<MessageSegment> buildReply(UserType chatType, Message trigger, User bot,
      ChatClient client, List<org.springframework.ai.chat.messages.Message> context, Map<String, Object> toolCtx) {
    if (context == null || context.isEmpty()) {
      return null;
    }

    String streamId = UUID.randomUUID().toString();
    String recipientUid = trigger.getFrom().getUid();
    // START：携带会话信息供前端定位当前气泡
    wsMessageSender.sendEventToUser(recipientUid, buildStreamStart(streamId, chatType, trigger, bot));

    StringBuilder sb = new StringBuilder();
    try {
      Flux<String> flux = client.prompt()
          .messages(context)
          .toolContext(toolCtx)
          .stream().content();
      flux.doOnNext(chunk -> {
        if (chunk != null && !chunk.isEmpty()) {
          sb.append(chunk);
          wsMessageSender.sendEventToUser(recipientUid,
              buildStreamPart(streamId, sb.toString()));
        }
      }).blockLast();
    } catch (Exception e) {
      FWLogUtil.warn("AI 模型流式调用失败，使用已有增量兜底");
      FWLogUtil.error(e);
    }

    String replyText = sb.length() == 0 ? null : sb.toString();
    if (replyText == null || replyText.isBlank()) {
      replyText = FALLBACK_REPLY;
    }

    List<MessageSegment> segments = new ArrayList<>();
    segments.add(new MarkdownSegment(replyText));
    if (chatType == UserType.GROUP) {
      segments.add(new MentionSegment(trigger.getFrom().getUid(), trigger.getFrom().getNickname()));
    }

    wsMessageSender.sendEventToUser(recipientUid, buildStreamEnd(streamId));
    return segments;
  }

  private Map<String, Object> buildStreamStart(String streamId, UserType chatType, Message trigger, User bot) {
    Map<String, Object> payload = new LinkedHashMap<>();
    payload.put("eventType", EventType.AI_STREAM_START.name());
    payload.put("streamId", streamId);
    payload.put("to", Map.of(
        "uid", trigger.getTo().getUid(),
        "type", chatType.name()));
    payload.put("from", Map.of(
        "uid", bot.getUid(),
        "nickname", bot.getNickname(),
        "id", bot.getId(),
        "avatar", bot.getAvatar() == null ? "" : bot.getAvatar()));
    return payload;
  }

  private Map<String, Object> buildStreamPart(String streamId, String content) {
    Map<String, Object> payload = new LinkedHashMap<>();
    payload.put("eventType", EventType.AI_STREAM_PART.name());
    payload.put("streamId", streamId);
    payload.put("content", content);
    return payload;
  }

  private Map<String, Object> buildStreamEnd(String streamId) {
    Map<String, Object> payload = new LinkedHashMap<>();
    payload.put("eventType", EventType.AI_STREAM_END.name());
    payload.put("streamId", streamId);
    return payload;
  }

  private boolean hasMentionOfBot(Message message, User bot) {
    if (message.getContent() == null) {
      return false;
    }
    for (MessageSegment segment : message.getContent()) {
      if (segment instanceof MentionSegment mention && bot.getUid().equals(mention.getUserUid())) {
        return true;
      }
    }
    return false;
  }
}