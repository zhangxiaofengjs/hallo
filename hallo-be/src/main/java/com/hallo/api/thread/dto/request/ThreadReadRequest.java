package com.hallo.api.thread.dto.request;

import lombok.Data;

/**
 * 推进消息列已读游标请求
 */
@Data
public class ThreadReadRequest {
  private Long lastReadReplyId;
}
