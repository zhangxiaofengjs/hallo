package com.hallo.batch.mapper.model;

import java.time.LocalDateTime;

import lombok.Data;
import lombok.experimental.Accessors;

/**
 * 批处理作业定义
 *
 * @author zhangxiaofeng
 * @create 2026年10月15日
 */
@Data
@Accessors(chain = true)
public class BatchJobDefinitionModel {
  private Long id;
  private String jobName;
  private String jobGroup;
  private String jobClass;
  private String description;
  private String cronExpression;
  private String status;
  private Long createdUserId;
  private Long updatedUserId;
  private LocalDateTime createdTime;
  private LocalDateTime updatedTime;
}
