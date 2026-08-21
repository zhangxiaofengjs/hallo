package com.hallo.api.webhook.handler;

import com.hallo.api.common.enums.WebhookEventType;
import com.hallo.api.webhook.dto.WebhookEvent;

/**
 * webhook 事件处理器接口：业务实现类放各 biz domain（如 com.hallo.api.xxx.handler）
 *
 * @author zhangxiaofeng
 */
public interface WebhookEventHandler {

  /** 声明处理的事件类型（枚举常量，如 ISSUE_CREATED） */
  WebhookEventType getEventType();

  /** 执行业务逻辑 */
  void handle(WebhookEvent event);
}
