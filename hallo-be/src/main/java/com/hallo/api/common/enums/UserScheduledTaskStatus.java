package com.hallo.api.common.enums;

/**
 * 用户定时任务状态枚举（入库 status 字段的取值）
 *
 * @author zhangxiaofeng
 * @create 2026年10月16日
 */
public enum UserScheduledTaskStatus {

  /** 可执行：注册到调度器，到点触发 */
  ACTIVE("ACTIVE"),
  /** 停用：保留记录，不注册触发器 */
  UNACTIVE("UNACTIVE"),
  /** 已失效：一次性任务已执行完 / Cron 已无后续触发，保留记录但不再触发 */
  EXPIRED("EXPIRED");

  /** 入库值（与 DB status 字段一致） */
  private final String code;

  UserScheduledTaskStatus(String code) {
    this.code = code;
  }

  public String getCode() {
    return code;
  }

  /**
   * 字符串 → 枚举；未注册的状态返回 null
   */
  public static UserScheduledTaskStatus fromCode(String code) {
    if (code == null) {
      return null;
    }
    for (UserScheduledTaskStatus status : values()) {
      if (status.code.equals(code)) {
        return status;
      }
    }
    return null;
  }
}
