package com.hallo.batch.scheduler;

import java.time.LocalDateTime;

import lombok.Data;

/**
 * 调度器中已注册作业的快照信息（供后台任务管理展示）
 *
 * @author zhangxiaofeng
 * @create 2026年10月15日
 */
@Data
public class RegisteredJobInfo {

  /** 作业名称 */
  private String jobName;

  /** 作业分组 */
  private String jobGroup;

  /** 作业实现类 */
  private String jobClass;

  /** 作业描述 */
  private String description;

  /** Cron 表达式 */
  private String cronExpression;

  /** 下一次执行时间 */
  private LocalDateTime nextFireTime;

  /** 触发器是否已暂停 */
  private boolean paused;
}
