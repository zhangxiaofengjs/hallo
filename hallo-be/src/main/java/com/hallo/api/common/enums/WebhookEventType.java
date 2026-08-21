package com.hallo.api.common.enums;

/**
 * webhook 事件类型枚举（与对接方 wire 字符串一一映射，作为 Handler 分发 key）
 *
 * <p>
 * 新事件类型在 Handler 注册处新增常量即可。
 *
 * @author zhangxiaofeng
 */
public enum WebhookEventType {

  /**
   * 发送消息事件
   * "payload":
   * {
   * "groupId": "e0b302dc-bd34-4fb7-afdd-78eac8606db7",
   * "type": "text",
   * "content": "来自 webhook 的消息内容",
   * "sender": "zhangxiaofeng",
   * }
   */
  MSG_SEND("msg.send");

  /** 对接方传入的字符串值（如 "issue.created"） */
  private final String code;

  WebhookEventType(String code) {
    this.code = code;
  }

  public String getCode() {
    return code;
  }

  /**
   * 字符串 → 枚举；未注册的类型返回 null（由调用方决定是否拒绝）
   */
  public static WebhookEventType fromCode(String code) {
    if (code == null) {
      return null;
    }
    for (WebhookEventType type : values()) {
      if (type.code.equals(code)) {
        return type;
      }
    }
    return null;
  }
}
