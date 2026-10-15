package com.hallo.api.system.batch.controller.response;

import java.time.LocalDateTime;

import lombok.Builder;
import lombok.Data;

/**
 * 批处理作业执行信息（上次执行结果）
 *
 * @author zhangxiaofeng
 * @create 2026年10月15日
 */
@Data
@Builder
public class BatchJobExecutionInfo {

  /** 执行状态：RUNNING / SUCCESS / FAILED */
  private String status;

  /** 结果消息 */
  private String resultMessage;

  /** 错误消息 */
  private String errorMessage;

  /** 开始时间 */
  private LocalDateTime startTime;

  /** 结束时间 */
  private LocalDateTime endTime;

  /** 消耗时长（毫秒） */
  private Long durationMs;

  /** 触发方式：SCHEDULER / MANUAL */
  private String triggeredBy;
}
