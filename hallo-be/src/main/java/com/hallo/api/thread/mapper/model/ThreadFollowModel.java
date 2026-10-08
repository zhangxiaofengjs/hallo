package com.hallo.api.thread.mapper.model;

import java.time.LocalDateTime;

import lombok.Data;
import lombok.experimental.Accessors;

/**
 * 消息列关注表行（关注关系 + 已读游标）
 */
@Data
@Accessors(chain = true)
public class ThreadFollowModel {
  private Long id;
  private Long userId;
  /** USER / GROUP（UserType 枚举名） */
  private String chatType;
  private Long threadId;
  private Long lastReadReplyId;
  private Long createdUserId;
  private Long updatedUserId;
  private LocalDateTime createdTime;
  private LocalDateTime updatedTime;
  private Long spaceId;
}
