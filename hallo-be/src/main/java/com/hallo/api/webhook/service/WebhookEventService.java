package com.hallo.api.webhook.service;

import org.springframework.stereotype.Service;

import com.hallo.api.common.enums.WebhookEventStatus;
import com.hallo.api.webhook.WebhookConstants;
import com.hallo.api.webhook.WebhookRateLimiter;
import com.hallo.api.webhook.controller.response.WebhookEventStatusResponse;
import com.hallo.api.webhook.dto.WebhookEvent;
import com.hallo.api.webhook.dto.WebhookReceiveResult;
import com.hallo.api.webhook.mapper.WebhookEventMapper;
import com.hallo.api.webhook.mapper.model.WebhookEventModel;
import com.hallo.api.webhook.mapper.model.WebhookTokenModel;
import com.hallo.api.webhook.mapper.parameter.WebhookEventParameter;
import com.hallo.fw.exception.WebhookFormatException;
import com.hallo.fw.exception.WebhookRateLimitException;
import com.hallo.fw.exception.WebhookSignatureException;
import com.hallo.fw.util.FWLogUtil;

/**
 * webhook 接收服务：同步部分只做「令牌校验 → 信封解析 → 入库去重」
 *
 * @author zhangxiaofeng
 */
@Service
public class WebhookEventService {

  private final WebhookTokenVerifier webhookTokenVerifier;
  private final WebhookEnvelopeParser webhookEnvelopeParser;
  private final WebhookEventMapper webhookEventMapper;
  private final WebhookRateLimiter webhookRateLimiter;

  public WebhookEventService(
      WebhookTokenVerifier webhookTokenVerifier,
      WebhookEnvelopeParser webhookEnvelopeParser,
      WebhookEventMapper webhookEventMapper,
      WebhookRateLimiter webhookRateLimiter) {
    this.webhookTokenVerifier = webhookTokenVerifier;
    this.webhookEnvelopeParser = webhookEnvelopeParser;
    this.webhookEventMapper = webhookEventMapper;
    this.webhookRateLimiter = webhookRateLimiter;
  }

  /**
   * 接收事件：令牌校验 → 解析 → 去重入库
   *
   * @return 接收结果（含事件与重复标记）；重复事件仍回 200，不处理
   */
  public WebhookReceiveResult doEvent(String token, String bodyJson) {
    WebhookTokenModel tokenInfo = webhookTokenVerifier.verify(token);
    if (tokenInfo == null) {
      throw new WebhookSignatureException("令牌无效");
    }
    // 频次限制：按令牌固定窗口计数，超限直接 429（在解析/入库前拦截）
    if (!webhookRateLimiter.tryAcquire(tokenInfo.getId())) {
      throw new WebhookRateLimitException("请求过于频繁，请稍后重试");
    }

    WebhookEvent event = webhookEnvelopeParser.parse(bodyJson);
    // caller 来自令牌（标识对接方）
    event.setCaller(tokenInfo.getCaller());

    WebhookEventModel record = new WebhookEventModel();
    record.setCaller(event.getCaller());
    record.setEventId(event.getEventId());
    record.setEventType(event.getEventType());
    record.setPayload(event.getPayload());
    record.setStatus(WebhookEventStatus.RECEIVED);
    record.setCreatedUserId(WebhookConstants.SYSTEM_USER_ID);
    record.setUpdatedUserId(WebhookConstants.SYSTEM_USER_ID);

    Long id = webhookEventMapper.insert(record);
    if (id == null) {
      FWLogUtil.info(String.format("webhook 事件 %s 已存在，去重忽略", event.getEventId()));
      return new WebhookReceiveResult(event, true);
    }
    event.setId(id);
    FWLogUtil.info(String.format("webhook 事件已受理 caller=%s eventId=%s", event.getCaller(), event.getEventId()));
    return new WebhookReceiveResult(event, false);
  }

  /**
   * 查询事件执行状态：令牌校验 → 按 caller + eventId 查询，限定只能查自己提交的事件
   *
   * @param token   令牌（请求头 X-Hallo-Webhook-Token）
   * @param eventId 对接方提交的事件唯一 ID
   * @return 事件状态；token 无效抛 WebhookSignatureException，事件不存在抛
   *         WebhookFormatException
   */
  public WebhookEventStatusResponse getEventStatus(String token, String eventId) {
    WebhookTokenModel tokenInfo = webhookTokenVerifier.verify(token);
    if (tokenInfo == null) {
      throw new WebhookSignatureException("令牌无效");
    }
    WebhookEventParameter param = new WebhookEventParameter();
    param.setCaller(tokenInfo.getCaller());
    param.setEventId(eventId);
    WebhookEventModel record = webhookEventMapper.getList(param).stream().findFirst().orElse(null);
    if (record == null) {
      throw new WebhookFormatException("事件不存在: " + eventId);
    }
    return new WebhookEventStatusResponse(record.getEventId(), record.getEventType(),
        record.getStatus() == null ? WebhookEventStatus.RECEIVED : record.getStatus(),
        record.getErrorMessage(), record.getProcessedAt());
  }
}
