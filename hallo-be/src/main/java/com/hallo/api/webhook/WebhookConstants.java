package com.hallo.api.webhook;

/**
 * webhook 模块常量
 *
 * @author zhangxiaofeng
 */
public final class WebhookConstants {

  /** webhook 接口无登录用户，系统写入统一用该标记（对应现有表 BIGINT NOT NULL 约定） */
  public static final Long SYSTEM_USER_ID = 0L;

  private WebhookConstants() {
  }
}
