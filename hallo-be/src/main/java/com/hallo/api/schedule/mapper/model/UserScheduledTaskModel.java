package com.hallo.api.schedule.mapper.model;

import java.time.LocalDateTime;

import lombok.Data;
import lombok.experimental.Accessors;

/**
 * 用户定时任务
 *
 * @author zhangxiaofeng
 * @create 2026年10月16日
 */
@Data
@Accessors(chain = true)
public class UserScheduledTaskModel {
  private Long id;
  /** 任务归属用户ID(t_user.c_id) */
  private Long userId;
  /** 用户需求，到点后作为提醒消息内容由机器人发出 */
  private String requirement;
  /** 触发Cron表达式 */
  private String cronExpression;
  /** 是否可执行：ACTIVE=可执行, UNACTIVE=停用 */
  private String status;
  private Long createdUserId;
  private Long updatedUserId;
  private LocalDateTime createdTime;
  private LocalDateTime updatedTime;
}
