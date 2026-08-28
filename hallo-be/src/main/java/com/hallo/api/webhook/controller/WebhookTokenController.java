package com.hallo.api.webhook.controller;

import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.hallo.api.webhook.controller.request.WebhookTokenCreateRequest;
import com.hallo.api.webhook.controller.response.WebhookTokenIssueResponse;
import com.hallo.api.webhook.controller.response.WebhookTokenResponse;
import com.hallo.api.webhook.service.WebhookTokenService;

import jakarta.validation.Valid;

/**
 * webhook 令牌管理（全局视图，登录用户可用）
 *
 * @author zhangxiaofeng
 */
@RestController
@RequestMapping("/api/webhook/token")
public class WebhookTokenController {

  private final WebhookTokenService webhookTokenService;

  public WebhookTokenController(WebhookTokenService webhookTokenService) {
    this.webhookTokenService = webhookTokenService;
  }

  /** 令牌列表（不含明文令牌与哈希） */
  @GetMapping
  public ResponseEntity<List<WebhookTokenResponse>> list() {
    return ResponseEntity.ok(webhookTokenService.list());
  }

  /**
   * 签发令牌（明文仅此一次返回）
   *
   * <p>
   * caller 为群组 uid，令牌仅能向该群发送消息
   *
   * POST {{baseUrl}}/api/webhook/token
   * Authorization: Bearer {{authToken}}
   * Content-Type: application/json
   * 
   * {
   * "caller": "e0b302dc-bd34-4fb7-afdd-78eac8606db7"
   * }
   */
  @PostMapping
  public ResponseEntity<WebhookTokenIssueResponse> create(
      @Valid @RequestBody WebhookTokenCreateRequest request) {
    return ResponseEntity.ok(webhookTokenService.issue(request.getCaller()));
  }

  /**
   * 吊销令牌
   * DELETE {{baseUrl}}/api/webhook/token/1
   * Authorization: Bearer {{authToken}}
   */
  @DeleteMapping("/{id}")
  public ResponseEntity<Void> revoke(@PathVariable Long id) {
    webhookTokenService.revoke(id);
    return ResponseEntity.noContent().build();
  }
}
