package com.hallo.api.chat.dto.request;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class ChatMessage {
  private MessageType type;
  private String fromId;
  private String toId;
  private String content;
  private String timestamp;
  private String targetType;
  private Long lastReadMessageId;

  // 消息类型枚举
  public enum MessageType {
    CHAT, // 普通聊天消息
    JOIN, // 用户加入通知
    LEAVE, // 用户离开通知
    TYPING, // 用户正在输入
    READ, // 消息已读通知
    VIEW // 用户进入/离开聊天界面
  }
}