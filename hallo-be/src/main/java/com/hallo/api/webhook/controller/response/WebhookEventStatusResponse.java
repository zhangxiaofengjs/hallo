package com.hallo.api.webhook.controller.response;

import java.time.LocalDateTime;

import com.hallo.api.common.enums.WebhookEventStatus;
import com.hallo.api.common.enums.WebhookEventType;

import lombok.AllArgsConstructor;
import lombok.Data;

/**
 * webhook 事件状态查询响应
 *
 * @author zhangxiaofeng
 */
@Data
@AllArgsConstructor
public class WebhookEventStatusResponse {

  private String eventId;

  private WebhookEventType eventType;

  /** 处理状态：RECEIVED/PROCESSING/SUCCESS/FAILED */
  private WebhookEventStatus status;

  /** 失败原因（仅在 FAILED 时非空） */
  private String errorMessage;

  /** 处理完成时间（未完成时为 null） */
  private LocalDateTime processedAt;
}