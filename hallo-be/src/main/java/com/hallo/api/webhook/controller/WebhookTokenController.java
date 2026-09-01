package com.hallo.api.webhook.controller;

import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.hallo.api.common.dto.response.HttpResponse;
import com.hallo.api.webhook.controller.request.WebhookTokenCreateRequest;
import com.hallo.api.webhook.service.WebhookTokenService;
import com.hallo.fw.annotation.SafeResponse;

import jakarta.validation.Valid;

/**
 * webhook 令牌管理（群组维度，仅群主可操作）
 *
 * @author zhangxiaofeng
 */
@RestController
@RequestMapping("/api/webhook/token")
@SafeResponse
public class WebhookTokenController {

  private final WebhookTokenService webhookTokenService;

  public WebhookTokenController(WebhookTokenService webhookTokenService) {
    this.webhookTokenService = webhookTokenService;
  }

  /** 查询指定群组的令牌（不含明文令牌与哈希），仅群主可见 */
  @GetMapping
  public HttpResponse list(@RequestParam String caller) {
    return HttpResponse.success(webhookTokenService.list(caller));
  }

  /**
   * 签发/刷新令牌（明文仅此一次返回），仅群主可操作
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
  public HttpResponse create(@Valid @RequestBody WebhookTokenCreateRequest request) {
    return HttpResponse.success(webhookTokenService.issue(request.getCaller()));
  }

  /**
   * 吊销令牌，仅该令牌所属群的群主可操作
   * DELETE {{baseUrl}}/api/webhook/token/1
   * Authorization: Bearer {{authToken}}
   */
  @DeleteMapping("/{id}")
  public HttpResponse revoke(@PathVariable Long id) {
    webhookTokenService.revoke(id);
    return HttpResponse.success(null);
  }
}
