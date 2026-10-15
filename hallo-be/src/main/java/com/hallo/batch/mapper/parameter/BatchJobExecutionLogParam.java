package com.hallo.batch.mapper.parameter;

import lombok.Data;
import lombok.experimental.Accessors;

/**
 * 批处理作业执行日志查询参数
 *
 * @author zhangxiaofeng
 * @create 2026年10月15日
 */
@Data
@Accessors(chain = true)
public class BatchJobExecutionLogParam {
  private Long definitionId;
  private String jobName;
  private String jobGroup;
  private String status;
  private Integer limit;
}
