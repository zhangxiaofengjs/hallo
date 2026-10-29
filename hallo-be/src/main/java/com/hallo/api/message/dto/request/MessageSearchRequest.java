package com.hallo.api.message.dto.request;

import java.time.LocalDateTime;

import lombok.Data;

/**
 * 消息搜索请求参数（跨会话按关键词搜根消息）
 */
@Data
public class MessageSearchRequest {
  /** 关键词（必填） */
  private String keyword;

  /** 发送者过滤（可选）：只搜该用户发送的消息 */
  private String fromUid;

  /** 返回条数，默认 20 */
  private int limit;

  private LocalDateTime startTime;

  private LocalDateTime endTime;
}
