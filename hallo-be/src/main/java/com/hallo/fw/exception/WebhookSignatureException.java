package com.hallo.fw.exception;

/**
 * webhook 令牌校验失败 → 401
 *
 * @author zhangxiaofeng
 */
public class WebhookSignatureException extends RuntimeException {

  public WebhookSignatureException(String message) {
    super(message);
  }
}
