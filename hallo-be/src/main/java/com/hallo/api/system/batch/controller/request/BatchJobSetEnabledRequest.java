package com.hallo.api.system.batch.controller.request;

import lombok.Data;

/**
 * 批处理作业启用/停用请求
 *
 * @author zhangxiaofeng
 * @create 2026年10月15日
 */
@Data
public class BatchJobSetEnabledRequest {
  /** 作业名称 */
  private String jobName;
  /** 作业分组 */
  private String jobGroup;
  /** 是否启用 */
  private boolean enabled;
}
