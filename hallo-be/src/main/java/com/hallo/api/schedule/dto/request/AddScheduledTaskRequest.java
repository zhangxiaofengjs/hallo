package com.hallo.api.schedule.dto.request;

import com.hallo.api.common.enums.UserScheduledTaskStatus;

import lombok.Data;

/**
 * 新增计划任务请求
 *
 * @author zhangxiaofeng
 * @create 2026年10月16日
 */
@Data
public class AddScheduledTaskRequest {
  /** 事件内容 */
  private String requirement;
  /** 触发 Cron 表达式 */
  private String cronExpression;
  /** 是否可执行 ACTIVE=启用 UNACTIVE=停用 */
  private UserScheduledTaskStatus status;
  /** 提醒发到哪类会话：GROUP=当前群，其余/缺省=私聊归属用户 */
  private String chatType;
  /** 群提醒时的群 uid（后端在空间内解析成群 id 落库） */
  private String targetUid;
  /** 触发时区（IANA，如 Asia/Tokyo）：cron 里的时刻按它解释；空则用服务器时区 */
  private String timeZone;
}
