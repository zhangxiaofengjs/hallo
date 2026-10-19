package com.hallo.batch.mapper.parameter;

import java.util.List;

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
  /** 批量按作业名过滤（如用户定时任务列表一次取回自己那几个作业） */
  private List<String> jobNames;
}
