package com.hallo.api.system.batch.controller.request;

import lombok.Data;

/**
 * 批处理作业手动触发请求
 *
 * @author zhangxiaofeng
 * @create 2026年10月15日
 */
@Data
public class BatchJobTriggerRequest {
  /** 作业名称 */
  private String jobName;
  /** 作业分组 */
  private String jobGroup;
}
