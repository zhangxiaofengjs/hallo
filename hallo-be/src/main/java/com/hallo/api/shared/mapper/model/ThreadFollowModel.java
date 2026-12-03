package com.hallo.api.shared.mapper.model;

import java.time.LocalDateTime;

import com.hallo.api.common.enums.UserType;

import lombok.Data;
import lombok.experimental.Accessors;

/**
 * 消息列关注表行（t_thread_follow：关注关系 + 已读游标）
 */
@Data
@Accessors(chain = true)
public class ThreadFollowModel {
  private Long id;
  private Long userId;
  private UserType chatType;
  private Long threadId;
  private Long lastReadReplyId;
  private Long createdUserId;
  private Long updatedUserId;
  private LocalDateTime createdTime;
  private LocalDateTime updatedTime;
  private Long spaceId;
}
