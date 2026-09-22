package com.hallo.fw.exception;

import java.util.Map;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import com.hallo.api.webhook.controller.WebhookEventController;
import com.hallo.fw.config.WebhookConfig;
import com.hallo.fw.util.FWLogUtil;

/**
 * webhook 接收接口专用异常处理：401/400 → {code, message}
 *
 * <p>
 * 仅对 {@link WebhookEventController} 生效（assignableTypes），不接管同包的
 * WebhookTokenController。
 *
 * <p>
 * 必须 {@code @Order(HIGHEST_PRECEDENCE)}：{@link GlobalExceptionHandler} 为
 * {@code LOWEST_PRECEDENCE}；若不声明更高优先级，WebhookSignatureException /
 * WebhookFormatException 会先被其 {@code Exception.class} 兜底处理成通用错误响应。
 *
 * @author zhangxiaofeng
 */
@RestControllerAdvice(assignableTypes = WebhookEventController.class)
@Order(Ordered.HIGHEST_PRECEDENCE)
public class WebhookExceptionHandler {

  private final long windowSeconds;

  public WebhookExceptionHandler(WebhookConfig webhookConfig) {
    this.windowSeconds = webhookConfig.getRateLimitWindowSeconds();
  }

  /** 令牌校验失败 → 401 */
  @ExceptionHandler(WebhookSignatureException.class)
  public ResponseEntity<Map<String, Object>> handleSignature(WebhookSignatureException e) {
    FWLogUtil.warn("webhook 鉴权失败: %s", e.getMessage());
    return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
        .body(Map.of("code", 401, "message", e.getMessage()));
  }

  /** 信封非法 → 400 */
  @ExceptionHandler(WebhookFormatException.class)
  public ResponseEntity<Map<String, Object>> handleFormat(WebhookFormatException e) {
    FWLogUtil.warn("webhook 信封非法: %s", e.getMessage());
    return ResponseEntity.status(HttpStatus.BAD_REQUEST)
        .body(Map.of("code", 400, "message", e.getMessage()));
  }

  /** 接收超频 → 429 + Retry-After */
  @ExceptionHandler(WebhookRateLimitException.class)
  public ResponseEntity<Map<String, Object>> handleRateLimit(WebhookRateLimitException e) {
    FWLogUtil.warn("webhook 接收超频: %s", e.getMessage());
    return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
        .header("Retry-After", String.valueOf(windowSeconds))
        .body(Map.of("code", 429, "message", e.getMessage()));
  }
}
