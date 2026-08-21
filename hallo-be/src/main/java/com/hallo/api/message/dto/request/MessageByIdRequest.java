package com.hallo.api.message.dto.request;

import com.hallo.api.common.enums.UserType;

import lombok.Data;

/**
 * 按 id 取消息（消息列根消息懒校验等场景）
 */
@Data
public class MessageByIdRequest {
  private Long id;
  private UserType type;
}
