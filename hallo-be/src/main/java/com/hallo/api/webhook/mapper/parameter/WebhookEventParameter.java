package com.hallo.api.webhook.mapper.parameter;

import lombok.Data;

/**
 * webhook 事件查询参数：id 与 (caller, eventId) 二选一
 *
 * @author zhangxiaofeng
 */
@Data
public class WebhookEventParameter {
  private Long id;
  private String caller;
  private String eventId;
}