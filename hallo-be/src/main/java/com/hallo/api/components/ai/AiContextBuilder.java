package com.hallo.api.components.ai;

import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.stereotype.Component;

import com.hallo.api.common.enums.MessageStatus;
import com.hallo.api.common.enums.UserType;
import com.hallo.api.common.vo.FileSegment;
import com.hallo.api.common.vo.ImageSegment;
import com.hallo.api.common.vo.MarkdownSegment;
import com.hallo.api.common.vo.MessageSegment;
import com.hallo.api.common.vo.QuoteSegment;
import com.hallo.api.shared.mapper.model.MessageRepositoryModel;
import com.hallo.api.shared.mapper.parameter.GroupMessageRepositoryParam;
import com.hallo.api.shared.mapper.parameter.UserMessageRepositoryParam;
import com.hallo.api.shared.repository.GroupMessageRepository;
import com.hallo.api.shared.repository.UserMessageRepository;

import lombok.RequiredArgsConstructor;

/**
 * AI 上下文构建器：把单聊 / 群聊的历史消息转成 Spring AI 消息列表。
 *
 * <p>
 * 直接走 shared 仓库层（不经过依赖登录上下文的 MessageService），机器人线程无
 * {@code SecurityContext}。角色按消息发送者是否为机器人拆分为
 * assistant / user。
 *
 * @author zhangxiaofeng
 */
@Component
@RequiredArgsConstructor
public class AiContextBuilder {

  private final UserMessageRepository userMessageRepository;
  private final GroupMessageRepository groupMessageRepository;

  /**
   * 构建上下文消息列表
   *
   * <p>
   * 过滤：主会话忽略消息列回复；消息列仅携带根消息与同列回复。
   * 内容抽取：文本段取文本，图片/文件段用 {@code [图片]}/{@code [文件]} 占位，
   * mention 等其余段忽略；抽空文本的消息整条跳过。
   *
   * @param chatType     会话类型（USER=单聊，GROUP=群聊）
   * @param peerId       单聊=对端用户ID，群聊=群ID
   * @param botId        机器人用户ID
   * @param speakerId    待归因的说话人ID（群聊=触发人ID，单聊=null）
   * @param speakerUid   说话人UID（单聊=null）
   * @param threadId     消息列根消息ID，null 表示主会话
   * @param maxMessages  最多携带的历史消息条数（用户与机器人消息都计入）
   * @param systemPrompt 系统提示词，空白则只带时间行
   * @return Spring AI 消息列表（升序）
   */
  public List<Message> build(UserType chatType, Long peerId, Long botId, Long speakerId, String speakerUid,
      Long threadId, int maxMessages, String systemPrompt, String timeZone) {
    List<MessageRepositoryModel> models = loadRecent(chatType, peerId, botId, speakerId, speakerUid,
        threadId, maxMessages);
    List<Message> messages = new ArrayList<>();
    messages.add(new SystemMessage(buildSystemPrompt(systemPrompt, timeZone)));
    for (MessageRepositoryModel model : models) {
      if (model.getStatus() == null || model.getStatus().intValue() != MessageStatus.NORMAL.getValue()) {
        continue;
      }
      if (threadId == null && model.getThreadId() != null) {
        continue;
      }
      if (threadId != null && !threadId.equals(model.getId()) && !threadId.equals(model.getThreadId())) {
        continue;
      }
      String text = extractText(model.getContent());
      if (text.isEmpty()) {
        continue;
      }
      messages.add(botId.equals(model.getFromId())
          ? new AssistantMessage(text)
          : new UserMessage(text));
    }
    return messages;
  }

  /**
   * 拼系统提示词：末尾追加服务端当前时刻（按客户端时区）。模型没有时钟，每轮都要告诉它「现在」，
   * 相对时间（昨天/明天）和用户问「几点」都以这一行为准；提示词为空时只带时间行。
   */
  static String buildSystemPrompt(String systemPrompt, String timeZone) {
    ZoneId zone = zoneOf(timeZone);
    String now = ZonedDateTime.now(zone)
        .format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss", Locale.CHINA));
    String timeLine = "现在是 " + now + "（" + zone.getId()
        + "），涉及'昨天'、'今天'、'明天'、'几点'等相对时间时以此为准。";
    return systemPrompt == null || systemPrompt.isBlank() ? timeLine : systemPrompt + "\n" + timeLine;
  }

  /** 客户端时区；空或非法时退回服务器时区（AI 回复不能因为时区参数挂掉） */
  private static ZoneId zoneOf(String timeZone) {
    if (timeZone == null || timeZone.isBlank()) {
      return ZoneId.systemDefault();
    }
    try {
      return ZoneId.of(timeZone);
    } catch (Exception e) {
      return ZoneId.systemDefault();
    }
  }

  /**
   * 按会话取最近 {@code maxMessages} 条（DESC → 升序）。
   * 群聊上下文限定为「说话人本人发言 + 机器人回复了该说话人」，
   * 避免多人在群 @ 机器人时上下文互相污染。
   */
  private List<MessageRepositoryModel> loadRecent(UserType chatType, Long peerId, Long botId, Long speakerId,
      String speakerUid, Long threadId, int maxMessages) {
    if (threadId != null) {
      return loadThreadRecent(chatType, peerId, botId, threadId, maxMessages);
    }
    List<MessageRepositoryModel> models;
    if (chatType == UserType.GROUP) {
      GroupMessageRepositoryParam parameter = new GroupMessageRepositoryParam();
      parameter.setLimit(maxMessages == 0 ? 1 : maxMessages);
      parameter.setStatus(MessageStatus.NORMAL.getValue());
      parameter.setToId(peerId);
      parameter.setFromId(speakerId);
      parameter.setBotId(botId);
      parameter.setMentionUserUid(speakerUid);
      models = groupMessageRepository.getMessageList(parameter);
    } else {
      UserMessageRepositoryParam parameter = new UserMessageRepositoryParam();
      parameter.setLimit(maxMessages == 0 ? 1 : maxMessages);
      parameter.setStatus(MessageStatus.NORMAL.getValue());
      parameter.setPeerId1(peerId);
      parameter.setPeerId2(botId);
      models = userMessageRepository.getMessageList(parameter);
    }
    Collections.reverse(models);
    return models;
  }

  private List<MessageRepositoryModel> loadThreadRecent(UserType chatType, Long peerId, Long botId,
      Long threadId, int maxMessages) {
    int limit = Math.max(maxMessages, 1);
    List<MessageRepositoryModel> replies;
    MessageRepositoryModel root;
    if (chatType == UserType.GROUP) {
      GroupMessageRepositoryParam parameter = new GroupMessageRepositoryParam();
      parameter.setLimit(limit);
      parameter.setStatus(MessageStatus.NORMAL.getValue());
      parameter.setToId(peerId);
      parameter.setThreadId(threadId);
      replies = new ArrayList<>(groupMessageRepository.getMessageList(parameter));
      root = groupMessageRepository.getMessageById(threadId);
    } else {
      UserMessageRepositoryParam parameter = new UserMessageRepositoryParam();
      parameter.setLimit(limit);
      parameter.setStatus(MessageStatus.NORMAL.getValue());
      parameter.setPeerId1(peerId);
      parameter.setPeerId2(botId);
      parameter.setThreadId(threadId);
      replies = new ArrayList<>(userMessageRepository.getMessageList(parameter));
      root = userMessageRepository.getMessageById(threadId);
    }
    Collections.reverse(replies);
    List<MessageRepositoryModel> models = new ArrayList<>();
    if (root != null && limit > 1) {
      models.add(root);
      int replySlots = limit - 1;
      models.addAll(replies.subList(Math.max(0, replies.size() - replySlots), replies.size()));
    } else {
      models.addAll(replies);
    }
    return models;
  }

  /**
   * 抽取段文本：markdown 取源码；图片/文件取 markdown 链接；引用快照递归取文本；
   * 其余系统段忽略。
   */
  private String extractText(List<MessageSegment> segments) {
    if (segments == null) {
      return "";
    }
    StringBuilder sb = new StringBuilder();
    for (MessageSegment segment : segments) {
      if (segment instanceof MarkdownSegment || segment instanceof ImageSegment
          || segment instanceof FileSegment || segment instanceof QuoteSegment) {
        sb.append(segment.getAsText());
      }
    }
    return sb.toString();
  }
}
