package com.hallo.fw.exception;

/**
 * webhook 信封格式非法 → 400
 *
 * @author zhangxiaofeng
 */
public class WebhookFormatException extends RuntimeException {

  public WebhookFormatException(String message) {
    super(message);
  }
}
