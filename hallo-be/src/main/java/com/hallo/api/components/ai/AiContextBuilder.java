package com.hallo.api.components.ai;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.stereotype.Component;

import com.hallo.api.common.enums.MessageStatus;
import com.hallo.api.common.enums.UserType;
import com.hallo.api.common.vo.MarkdownSegment;
import com.hallo.api.common.vo.MessageSegment;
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
   * 过滤：撤回（status=1）与消息列回复（threadId != null）不参与。
   * 内容抽取：文本段取文本，图片/文件段用 {@code [图片]}/{@code [文件]} 占位，
   * mention 等其余段忽略；抽空文本的消息整条跳过。
   *
   * @param chatType     会话类型（USER=单聊，GROUP=群聊）
   * @param peerId       单聊=对端用户ID，群聊=群ID
   * @param botId        机器人用户ID
   * @param speakerId    待归因的说话人ID（群聊=触发人ID，单聊=null）
   * @param speakerUid   说话人UID（单聊=null）
   * @param maxMessages  最多携带的历史消息条数（用户与机器人消息都计入）
   * @param systemPrompt 系统提示词，空白则不插入
   * @return Spring AI 消息列表（升序）
   */
  public List<Message> build(UserType chatType, Long peerId, Long botId, Long speakerId, String speakerUid,
      int maxMessages, String systemPrompt) {
    List<MessageRepositoryModel> models = loadRecent(chatType, peerId, botId, speakerId, speakerUid, maxMessages);
    List<Message> messages = new ArrayList<>();
    if (systemPrompt != null && !systemPrompt.isBlank()) {
      String today = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE);
      messages.add(new SystemMessage(systemPrompt + "\n今天是 " + today + "，涉及'昨天'、'今天'、'近期'等相对日期时以此日期为准。"));
    }
    for (MessageRepositoryModel model : models) {
      if (model.getStatus() == null || model.getStatus().intValue() != MessageStatus.NORMAL.getValue()) {
        continue;
      }
      if (model.getThreadId() != null) {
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
   * 按会话取最近 {@code maxMessages} 条（DESC → 升序）。
   * 群聊上下文限定为「说话人本人发言 + 机器人回复了该说话人」，
   * 避免多人在群 @ 机器人时上下文互相污染。
   */
  private List<MessageRepositoryModel> loadRecent(UserType chatType, Long peerId, Long botId, Long speakerId,
      String speakerUid, int maxMessages) {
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

  /**
   * 抽取段文本：文本统一按 markdown 存储，直接取 markdown 源码（行内图片以 ![..](url) 形式
   * 内嵌其中一并进入上下文）；其余段（文件/系统等）忽略。
   */
  private String extractText(List<MessageSegment> segments) {
    if (segments == null) {
      return "";
    }
    StringBuilder sb = new StringBuilder();
    for (MessageSegment segment : segments) {
      if (segment instanceof MarkdownSegment md) {
        sb.append(md.getContent());
      }
    }
    return sb.toString();
  }
}