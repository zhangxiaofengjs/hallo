package com.hallo.fw.exception;

/**
 * webhook 接收超频 → 429（请求过于频繁，对接方应按 Retry-After 退避重试）
 *
 * @author zhangxiaofeng
 */
public class WebhookRateLimitException extends RuntimeException {

  public WebhookRateLimitException(String message) {
    super(message);
  }
}
