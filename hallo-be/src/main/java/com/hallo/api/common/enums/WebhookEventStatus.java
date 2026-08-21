package com.hallo.api.common.enums;

/**
 * webhook 事件状态枚举（入库 status 字段的取值）
 *
 * @author zhangxiaofeng
 */
public enum WebhookEventStatus {

  /** 已受理待处理 */
  RECEIVED("RECEIVED"),
  /** 处理中 */
  PROCESSING("PROCESSING"),
  /** 处理成功 */
  SUCCESS("SUCCESS"),
  /** 处理失败 */
  FAILED("FAILED");

  /** 入库值（与 DB status 字段一致） */
  private final String code;

  WebhookEventStatus(String code) {
    this.code = code;
  }

  public String getCode() {
    return code;
  }

  /**
   * 字符串 → 枚举；未注册的状态返回 null
   */
  public static WebhookEventStatus fromCode(String code) {
    if (code == null) {
      return null;
    }
    for (WebhookEventStatus status : values()) {
      if (status.code.equals(code)) {
        return status;
      }
    }
    return null;
  }
}
