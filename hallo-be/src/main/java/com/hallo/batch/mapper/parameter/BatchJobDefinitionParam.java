package com.hallo.batch.mapper.parameter;

import lombok.Data;
import lombok.experimental.Accessors;

/**
 * 批处理作业定义查询参数
 *
 * @author zhangxiaofeng
 * @create 2026年10月15日
 */
@Data
@Accessors(chain = true)
public class BatchJobDefinitionParam {
  private Long id;
  private String jobName;
  private String jobGroup;
  private String status;
}
