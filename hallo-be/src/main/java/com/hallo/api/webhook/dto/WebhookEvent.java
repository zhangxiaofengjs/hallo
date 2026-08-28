package com.hallo.api.webhook.dto;

import com.hallo.api.common.enums.WebhookEventType;

import lombok.Data;

/**
 * webhook 标准事件：信封 + 令牌上下文，分发给 Handler
 *
 * @author zhangxiaofeng
 */
@Data
public class WebhookEvent {

  /** webhook_events.id（入库后回填，异步更新状态用） */
  private Long id;

  /** 对接方标识（来自令牌；MSG_SEND 场景即目标群组 uid） */
  private String caller;

  private String eventId;

  /** 事件类型（枚举，作为 Handler 分发 key） */
  private WebhookEventType eventType;

  /** 业务数据 JSON 字符串，由 Handler 自行解析所需字段 */
  private String payload;
}
