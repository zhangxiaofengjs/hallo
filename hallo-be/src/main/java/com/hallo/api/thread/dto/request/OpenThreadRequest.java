package com.hallo.api.thread.dto.request;

import lombok.Data;

/**
 * 打开消息列请求（chatType 为小写 user/group）
 */
@Data
public class OpenThreadRequest {
  private Long threadId;
  private String chatType;
}
