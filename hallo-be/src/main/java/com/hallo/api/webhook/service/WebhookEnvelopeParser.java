package com.hallo.api.webhook.service;

import org.springframework.stereotype.Component;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.hallo.api.common.enums.WebhookEventType;
import com.hallo.api.webhook.dto.WebhookEvent;
import com.hallo.fw.exception.WebhookFormatException;

import lombok.extern.slf4j.Slf4j;

/**
 * webhook 信封解析器：校验必填字段，转成 WebhookEvent；格式非法抛 WebhookFormatException
 *
 * @author zhangxiaofeng
 */
@Component
@Slf4j
public class WebhookEnvelopeParser {

  private final ObjectMapper objectMapper;

  public WebhookEnvelopeParser(ObjectMapper objectMapper) {
    this.objectMapper = objectMapper;
  }

  public WebhookEvent parse(String bodyJson) {
    if (bodyJson == null || bodyJson.isBlank()) {
      throw new WebhookFormatException("请求体为空");
    }
    JsonNode root;
    try {
      root = objectMapper.readTree(bodyJson);
    } catch (Exception e) {
      throw new WebhookFormatException("请求体不是合法 JSON");
    }
    if (root == null || !root.isObject()) {
      throw new WebhookFormatException("请求体必须是 JSON 对象");
    }

    String eventId = root.path("eventId").asText(null);
    String eventType = root.path("eventType").asText(null);
    if (eventId == null || eventId.isBlank()) {
      throw new WebhookFormatException("缺少必填字段 eventId");
    }
    if (eventType == null || eventType.isBlank()) {
      throw new WebhookFormatException("缺少必填字段 eventType");
    }
    JsonNode payloadNode = root.get("payload");
    if (payloadNode == null || !payloadNode.isObject()) {
      throw new WebhookFormatException("缺少必填字段 payload（需为 JSON 对象）");
    }

    // 未注册的事件类型直接拒绝，避免未知类型流入分发/落库
    WebhookEventType type = WebhookEventType.fromCode(eventType);
    if (type == null) {
      throw new WebhookFormatException("未知事件类型: " + eventType);
    }

    WebhookEvent event = new WebhookEvent();
    event.setEventId(eventId);
    event.setEventType(type);
    // payload 不在此处反序列化，原样以 JSON 字符串透传给 Handler，由 Handler 解析所需数据
    event.setPayload(payloadNode.toString());
    return event;
  }
}
