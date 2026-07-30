package com.hallo.api.chat.dto.request;

import com.hallo.api.common.enums.ChatEventType;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class ChatMessage {
  private ChatEventType type;
  private String fromId;
  private String toId;
  private String content;
  private String timestamp;
  private String targetType;
  private Long lastReadMessageId;
}