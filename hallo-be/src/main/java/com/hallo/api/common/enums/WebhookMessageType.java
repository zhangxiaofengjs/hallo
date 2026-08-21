package com.hallo.api.common.enums;

/**
 * webhook 消息类型枚举（MSG_SEND payload 的 type 字段，与对接方 wire 字符串一一映射）
 *
 * @author zhangxiaofeng
 */
public enum WebhookMessageType {

  TEXT("text");

  /** 对接方传入的字符串值（如 "text"） */
  private final String code;

  WebhookMessageType(String code) {
    this.code = code;
  }

  public String getCode() {
    return code;
  }

  /**
   * 字符串 → 枚举；未注册的类型返回 null（由调用方决定是否拒绝）
   */
  public static WebhookMessageType fromCode(String code) {
    if (code == null) {
      return null;
    }
    for (WebhookMessageType type : values()) {
      if (type.code.equals(code)) {
        return type;
      }
    }
    return null;
  }
}