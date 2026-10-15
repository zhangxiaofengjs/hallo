package com.hallo.batch.event;

import java.time.LocalDateTime;

import lombok.Getter;

/**
 * 批处理作业完成事件
 * 在作业执行完毕后发布（无论成功或失败），供通知监听器消费
 *
 * @author zhangxiaofeng
 * @create 2026年10月15日
 */
@Getter
public class BatchJobCompletedEvent {

  /** 作业定义ID */
  private final Long definitionId;

  /** 作业名称 */
  private final String jobName;

  /** 作业分组 */
  private final String jobGroup;

  /** 执行日志ID */
  private final Long executionLogId;

  /** 执行状态 */
  private final String status;

  /** 执行结果描述 */
  private final String resultMessage;

  /** 错误信息 */
  private final String errorMessage;

  /** 执行耗时（毫秒） */
  private final Long durationMs;

  /** 开始时间 */
  private final LocalDateTime startTime;

  /** 结束时间 */
  private final LocalDateTime endTime;

  /** 触发方式 */
  private final String triggeredBy;

  public BatchJobCompletedEvent(Long definitionId, String jobName, String jobGroup,
          Long executionLogId, String status, String resultMessage,
          String errorMessage, Long durationMs, LocalDateTime startTime,
          LocalDateTime endTime, String triggeredBy) {
    this.definitionId = definitionId;
    this.jobName = jobName;
    this.jobGroup = jobGroup;
    this.executionLogId = executionLogId;
    this.status = status;
    this.resultMessage = resultMessage;
    this.errorMessage = errorMessage;
    this.durationMs = durationMs;
    this.startTime = startTime;
    this.endTime = endTime;
    this.triggeredBy = triggeredBy;
  }
}
