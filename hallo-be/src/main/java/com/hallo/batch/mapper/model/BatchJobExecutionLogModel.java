package com.hallo.batch.mapper.model;

import java.time.LocalDateTime;

import lombok.Data;
import lombok.experimental.Accessors;

/**
 * 批处理作业执行日志
 *
 * @author zhangxiaofeng
 * @create 2026年10月15日
 */
@Data
@Accessors(chain = true)
public class BatchJobExecutionLogModel {
  private Long id;
  private Long definitionId;
  private String jobName;
  private String jobGroup;
  private LocalDateTime startTime;
  private LocalDateTime endTime;
  private Long durationMs;
  private String status;
  private String resultMessage;
  private String errorMessage;
  private String resultData;
  private String triggeredBy;
  private Long createdUserId;
  private Long updatedUserId;
  private LocalDateTime createdTime;
  private LocalDateTime updatedTime;
}
