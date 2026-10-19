package com.hallo.api.schedule.dto.request;

import lombok.Data;

/**
 * 删除计划任务请求
 *
 * @author zhangxiaofeng
 * @create 2026年10月16日
 */
@Data
public class DeleteScheduledTaskRequest {
  /** 任务ID */
  private Long id;
}
