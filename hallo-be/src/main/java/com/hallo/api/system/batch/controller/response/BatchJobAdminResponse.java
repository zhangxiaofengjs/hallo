package com.hallo.api.system.batch.controller.response;

import java.time.LocalDateTime;

import lombok.Builder;
import lombok.Data;

/**
 * 批处理作业管理响应（后台计划任务管理页面）
 *
 * @author zhangxiaofeng
 * @create 2026年10月15日
 */
@Data
@Builder
public class BatchJobAdminResponse {

  /** 定义表ID（动态加入的任务为空） */
  private Long id;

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

  /** 任务来源：DEFINITION=定义表 / DYNAMIC=动态加入 */
  private String source;

  /** 作业状态：ACTIVE / UNACTIVE */
  private String status;

  /** 是否启用 */
  private boolean enabled;

  /** 是否已注册到调度器 */
  private boolean registered;

  /** 下一次执行时间 */
  private LocalDateTime nextFireTime;

  /** 上次执行结果 */
  private BatchJobExecutionInfo lastExecution;
}
