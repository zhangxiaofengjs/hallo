package com.hallo.api.webhook.dto;

/**
 * webhook 事件接收结果：事件 + 是否重复（同一 caller 下 eventId 已存在）
 *
 * @author zhangxiaofeng
 */
public class WebhookReceiveResult {

  /** 解析后的事件；重复时仍携带 eventId/eventType/payload 供调用方判断 */
  private final WebhookEvent event;

  /** 是否重复事件（去重忽略） */
  private final boolean duplicate;

  public WebhookReceiveResult(WebhookEvent event, boolean duplicate) {
    this.event = event;
    this.duplicate = duplicate;
  }

  public WebhookEvent getEvent() {
    return event;
  }

  public boolean isDuplicate() {
    return duplicate;
  }
}