package com.hallo.api.webhook.service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import com.hallo.api.common.enums.WebhookEventStatus;
import com.hallo.api.common.enums.WebhookEventType;
import com.hallo.api.webhook.WebhookConstants;
import com.hallo.api.webhook.dto.WebhookEvent;
import com.hallo.api.webhook.handler.WebhookEventHandler;
import com.hallo.api.webhook.mapper.WebhookEventMapper;
import com.hallo.api.webhook.mapper.model.WebhookEventModel;
import com.hallo.api.webhook.mapper.parameter.WebhookEventParameter;
import com.hallo.fw.util.FWLogUtil;

/**
 * webhook 异步分发服务：按 type 找 Handler 执行，更新记录状态
 *
 * @author zhangxiaofeng
 */
@Service
public class WebhookDispatchService {

  private final WebhookEventMapper webhookEventMapper;
  private final Map<WebhookEventType, WebhookEventHandler> handlers;

  public WebhookDispatchService(WebhookEventMapper webhookEventMapper,
      List<WebhookEventHandler> handlerList) {
    this.webhookEventMapper = webhookEventMapper;
    this.handlers = handlerList.stream()
        .collect(Collectors.toMap(handler -> handler.getEventType(), Function.identity()));
  }

  /**
   * 异步分发并更新状态；业务失败记 FAILED + error_message，不打扰对接方（已回 200）
   */
  @Async("webhookExecutor")
  public void dispatchAsync(WebhookEvent event) {
    WebhookEventHandler handler = handlers.get(event.getEventType());
    if (handler == null) {
      // 无处理器：事件已受理但无消费者，保持 RECEIVED，不作为失败
      FWLogUtil.warn("webhook 事件 %s 无处理器，忽略 eventId=%s", event.getEventType().getCode(), event.getEventId());
      return;
    }
    updateStatus(event.getId(), WebhookEventStatus.PROCESSING, null, null);
    try {
      handler.handle(event);
      updateStatus(event.getId(), WebhookEventStatus.SUCCESS, null, LocalDateTime.now());
      FWLogUtil.info(String.format("webhook 事件 %s 处理成功 eventId=%s", event.getEventType().getCode(), event.getEventId()));
    } catch (Exception e) {
      FWLogUtil.error(String.format("webhook 事件 %s 处理失败 eventId=%s", event.getEventType().getCode(), event.getEventId()));
      FWLogUtil.error(e);
      updateStatus(event.getId(), WebhookEventStatus.FAILED, e.getMessage(), null);
    }
  }

  /**
   * 更新事件状态：先查 DB 记录再整行更新（不做 <if> 动态部分更新）；updater 固定为系统标记
   */
  private void updateStatus(Long id, WebhookEventStatus status, String errorMessage, LocalDateTime processedAt) {
    WebhookEventParameter param = new WebhookEventParameter();
    param.setId(id);
    WebhookEventModel record = webhookEventMapper.getList(param).stream().findFirst().orElse(null);
    if (record == null) {
      FWLogUtil.warn("webhook 事件记录不存在，跳过状态更新 id=%s", id);
      return;
    }
    record.setStatus(status);
    record.setErrorMessage(errorMessage);
    record.setProcessedAt(processedAt);
    record.setUpdatedUserId(WebhookConstants.SYSTEM_USER_ID);
    webhookEventMapper.update(record);
  }
}
