package com.hallo.api.webhook.controller;

import java.util.Map;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.hallo.api.webhook.controller.response.WebhookEventStatusResponse;
import com.hallo.api.webhook.dto.WebhookReceiveResult;
import com.hallo.api.webhook.service.WebhookDispatchService;
import com.hallo.api.webhook.service.WebhookEventService;
import com.hallo.fw.config.WebhookConfig;

import jakarta.servlet.http.HttpServletRequest;

/**
 * webhook 接收接口（外部系统对接；令牌鉴权，permitAll，不走 JWT）
 *
 * @author zhangxiaofeng
 */
@RestController
@RequestMapping("/api/webhook/event")
public class WebhookEventController {

  private final WebhookEventService webhookEventService;
  private final WebhookDispatchService webhookDispatchService;
  private final WebhookConfig webhookConfig;

  public WebhookEventController(WebhookEventService webhookReceiveService,
      WebhookDispatchService webhookDispatchService,
      WebhookConfig webhookConfig) {
    this.webhookEventService = webhookReceiveService;
    this.webhookDispatchService = webhookDispatchService;
    this.webhookConfig = webhookConfig;
  }

   /**
   * 接收事件：同步校验+入库后立即回 200，异步分发
   * POST {{baseUrl}}/api/webhook/event
   * X-Hallo-Webhook-Token: {{webhookToken}}（header 缺失时回退查询参数 ?token=xxx）
   * Content-Type: application/json
   * 
   * {
   * "eventId": "robot-002",
   * "eventType": "msg.send",
   * "async": "true",
   * "payload": {
   * "groupId": "e0b302dc-bd34-4fb7-afdd-78eac8606db7",
   * "type": "text",
   * "content": "来自 webhook 的消息内容",
   * "sender": "zhangxiaofeng",
   * }
   * }
   */
  @PostMapping
  public ResponseEntity<Map<String, Object>> doEvent(HttpServletRequest request,
      @RequestBody String body) {
    String token = request.getHeader(webhookConfig.getTokenHeader());
    if (token == null || token.isBlank()) {
      token = request.getParameter("token");
    }
    WebhookReceiveResult result = webhookEventService.doEvent(token, body);
    if (!result.isDuplicate()) {
      webhookDispatchService.dispatchAsync(result.getEvent());
    }
    return ResponseEntity.ok(Map.of("code", 200, "message",
        Map.of("result", result.isDuplicate() ? "duplicate" : "success")));
  }

  /**
   * 查询事件执行状态（对接方凭令牌查询自己提交的事件）
   * GET {{baseUrl}}/api/webhook/event/status?eventId=robot-002
   * X-Hallo-Webhook-Token: {{webhookToken}}
   */
  @GetMapping("/status")
  public WebhookEventStatusResponse getEventStatus(HttpServletRequest request,
      @RequestParam("eventId") String eventId) {
    String token = request.getHeader(webhookConfig.getTokenHeader());
    return webhookEventService.getEventStatus(token, eventId);
  }
}
