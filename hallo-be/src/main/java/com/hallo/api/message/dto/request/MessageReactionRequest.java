package com.hallo.api.message.dto.request;

import com.hallo.api.common.enums.UserType;

import lombok.Data;

/**
 * 消息表情反应请求（添加/移除）
 */
@Data
public class MessageReactionRequest {
  private Long messageId;
  private UserType type;
  private String reaction;
}
