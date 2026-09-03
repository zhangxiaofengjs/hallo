package com.hallo.api.ai.service;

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
import com.hallo.api.common.vo.FileSegment;
import com.hallo.api.common.vo.ImageSegment;
import com.hallo.api.common.vo.MarkdownSegment;
import com.hallo.api.common.vo.MessageSegment;
import com.hallo.api.common.vo.TextSegment;
import com.hallo.api.shared.mapper.model.MessageRepositoryModel;
import com.hallo.api.shared.mapper.parameter.MessageRepositoryParam;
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
   * @param maxMessages  最多携带的历史消息条数（用户与机器人消息都计入）
   * @param systemPrompt 系统提示词，空白则不插入
   * @return Spring AI 消息列表（升序）
   */
  public List<Message> build(UserType chatType, Long peerId, Long botId, int maxMessages, String systemPrompt) {
    List<MessageRepositoryModel> models = loadRecent(chatType, peerId, botId, maxMessages);
    List<Message> messages = new ArrayList<>();
    if (systemPrompt != null && !systemPrompt.isBlank()) {
      messages.add(new SystemMessage(systemPrompt));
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
   * 按会话取最近 {@code maxMessages} 条（DESC → 升序）
   */
  private List<MessageRepositoryModel> loadRecent(UserType chatType, Long peerId, Long botId, int maxMessages) {
    MessageRepositoryParam parameter = new MessageRepositoryParam();
    parameter.setForward(false);
    parameter.setLimit(maxMessages == 0 ? 1 : maxMessages);
    parameter.setRootId(null);
    parameter.setStatus(MessageStatus.NORMAL.getValue());
    if (chatType == UserType.GROUP) {
      parameter.setTo(peerId);
    } else {
      parameter.setFrom(peerId);
      parameter.setTo(botId);
    }
    List<MessageRepositoryModel> models = new ArrayList<>(chatType == UserType.GROUP
        ? groupMessageRepository.getMessageList(parameter)
        : userMessageRepository.getMessageList(parameter));
    Collections.reverse(models);
    return models;
  }

  /**
   * 抽取段文本：文本段拼接，图片/文件段占位，其余段忽略
   */
  private String extractText(List<MessageSegment> segments) {
    if (segments == null) {
      return "";
    }
    StringBuilder sb = new StringBuilder();
    for (MessageSegment segment : segments) {
      if (segment instanceof TextSegment text) {
        if (text.getContent() != null) {
          sb.append(text.getContent());
        }
      } else if (segment instanceof MarkdownSegment md) {
        sb.append(md.getContent());
      } else if (segment instanceof ImageSegment) {
      } else if (segment instanceof FileSegment) {
      }
    }
    return sb.toString();
  }
}