package com.hallo.api.schedule.mapper.model;

import java.time.LocalDateTime;

import com.hallo.api.common.enums.UserScheduledTaskStatus;
import com.hallo.api.common.enums.UserType;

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
  /** 空间ID(t_space.c_id)：创建任务时所处的空间，到点后提醒消息也发在这个空间 */
  private Long spaceId;
  /** 任务归属用户ID(t_user.c_id)：只有他能看/改/删这条任务 */
  private Long ownerId;
  /** 提醒发到哪类会话：USER=私聊归属用户, GROUP=群聊 */
  private UserType chatType;
  /** 提醒目标：USER 为归属用户ID，GROUP 为群组ID(t_group.c_id) */
  private Long targetId;
  /** 触发时区（IANA，如 Asia/Tokyo）：cron 里的时刻按这个时区解释 */
  private String timeZone;
  /** 用户需求，到点后作为提醒消息内容由机器人发出 */
  private String requirement;
  /** 触发Cron表达式 */
  private String cronExpression;
  /** 是否可执行：ACTIVE=可执行, UNACTIVE=停用 */
  private UserScheduledTaskStatus status;
  private Long createdUserId;
  private Long updatedUserId;
  private LocalDateTime createdTime;
  private LocalDateTime updatedTime;
}
