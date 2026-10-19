package com.hallo.api.schedule.dto.request;

import com.hallo.api.common.enums.UserScheduledTaskStatus;

import lombok.Data;

/**
 * 修改计划任务请求
 *
 * <p>不含提醒目标：任务是发私聊还是发到群，建好后不允许改。
 *
 * @author zhangxiaofeng
 * @create 2026年10月16日
 */
@Data
public class UpdateScheduledTaskRequest {
  /** 任务ID */
  private Long id;
  /** 事件内容 */
  private String requirement;
  /** 触发 Cron 表达式 */
  private String cronExpression;
  /** 是否可执行 ACTIVE=启用 UNACTIVE=停用 */
  private UserScheduledTaskStatus status;
  /** 触发时区（IANA）：与本次填的 cron 配套，空则用服务器时区 */
  private String timeZone;
}
