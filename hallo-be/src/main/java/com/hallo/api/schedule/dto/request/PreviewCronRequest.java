package com.hallo.api.schedule.dto.request;

import lombok.Data;

/**
 * Cron 表达式预览请求
 *
 * @author zhangxiaofeng
 * @create 2026年10月16日
 */
@Data
public class PreviewCronRequest {
  /** 待校验并预览的 Cron 表达式 */
  private String cronExpression;
  /** 触发时区（IANA）：预览要按和实际触发一致的时区算，空则用服务器时区 */
  private String timeZone;
}
