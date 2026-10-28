package com.hallo.api.user.dto;

import java.time.LocalDateTime;

import lombok.Data;
import lombok.experimental.Accessors;

/**
 * 群组消息统计信息（未读数+最后消息时间）
 */
@Data
@Accessors(chain = true)
public class GroupMessageInfo {
  private Long groupId;
  private Integer unread;
  /** 未读消息中 @了本人（含 @所有人）的条数 */
  private Integer mentionUnread;
  /** 未读消息中 群公告 的条数 */
  private Integer announcementUnread;
  /** 未读消息中 群签到 的条数 */
  private Integer checkinUnread;
  private LocalDateTime lastMessageTime;
}
