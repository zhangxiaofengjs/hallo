package com.hallo.api.system.batch.controller.request;

import lombok.Data;

/**
 * 批处理作业 Cron 表达式更新请求
 *
 * @author zhangxiaofeng
 * @create 2026年10月15日
 */
@Data
public class BatchJobUpdateCronRequest {
  /** 作业名称 */
  private String jobName;
  /** 作业分组 */
  private String jobGroup;
  /** 新的 Cron 表达式 */
  private String cronExpression;
}
