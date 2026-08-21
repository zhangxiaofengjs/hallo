package com.hallo.api.webhook.mapper.model;

import java.time.LocalDateTime;

import com.hallo.api.common.enums.WebhookEventStatus;
import com.hallo.api.common.enums.WebhookEventType;

import lombok.Data;

/**
 * webhook_events 表 Model
 *
 * @author zhangxiaofeng
 */
@Data
public class WebhookEventModel {

  private Long id;

  private String caller;

  private String eventId;

  /** 事件类型（枚举，code 为 wire 字符串如 issue.created） */
  private WebhookEventType eventType;

  /** JSON 字符串（标准化业务数据），DB 列 payload JSONB */
  private String payload;

  /** 处理状态（枚举，code 为入库字符串如 RECEIVED） */
  private WebhookEventStatus status;

  private String errorMessage;

  private LocalDateTime processedAt;

  private Long createdUserId;;

  private Long updatedUserId;

  private LocalDateTime createTime;

  private LocalDateTime updateTime;
}
