package com.hallo.batch.job;

import lombok.Data;

/**
 * 批处理作业参数。
 *
 * @author zhangxiaofeng
 * @create 2026年10月15日
 */
@Data
public class BatchJobParam {
  // 是否手动触发
  private boolean manual = false;
  // 触发的人
  private Long userId;
}
