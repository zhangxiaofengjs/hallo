package com.hallo.api.common.enums;

/**
 * WebSocket 事件类型枚举
 */
public enum UserEventType {
  FRIEND_REMOVED,
  FRIEND_ADDED,
  RECALL_FAILED,
  SEND_FAILED,
  WS_ERROR,
  USER_ONLINE,
  USER_OFFLINE,
  ANNOUNCEMENT_CREATED,
  ANNOUNCEMENT_UPDATED,
  ANNOUNCEMENT_DELETED,
  ANNOUNCEMENT_PINNED,
  ANNOUNCEMENT_READ,
  CHECKIN_CREATED,
  CHECKIN_JOINED,
  CHECKIN_CLOSED,
  GROUP_MEMBER_ADDED,
  GROUP_MEMBER_REMOVED,
  GROUP_UPDATED,
  GROUP_USER_CHANGED,
  GROUP_ROLE_CHANGED,
  USER_AVATAR_UPDATED, // 用户头像更新（如机器人头像）
  AI_STREAM_START, // ha-bot的流式开始
  AI_STREAM_PART, // ha-bot的流式中...
  AI_STREAM_END, // ha-bot的流式结束
  MESSAGE_REACTION, // 消息的表情点赞
  SPACE_UNREAD, // 跨空间未读计数（{spaceUid, unread}，无内容）
  SPACE_UPDATED, // 空间基本信息变更（{spaceUid, name, avatar, description}，发给全体成员的所有端）
  SCHEDULED_TASK_FORM_OPEN, // 机器人打开计划任务新建画面（{requirement, cronExpression} 为预填值）
  SCHEDULED_TASK_LIST_OPEN // 机器人打开计划任务一览画面（{chatType, targetUid} 为当前会话范围）
}
