package com.hallo.api.schedule.mapper.parameter;

import com.hallo.api.common.enums.UserScheduledTaskStatus;
import com.hallo.api.common.enums.UserType;

import lombok.Data;
import lombok.experimental.Accessors;

/**
 * 用户定时任务查询参数
 *
 * @author zhangxiaofeng
 * @create 2026年10月16日
 */
@Data
@Accessors(chain = true)
public class UserScheduledTaskParam {
  private Long id;
  private Long spaceId;
  private Long ownerId;
  private UserScheduledTaskStatus status;
  private UserType chatType;
  private Long targetId;
}
