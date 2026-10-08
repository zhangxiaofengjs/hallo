package com.hallo.api.thread.mapper.model;

import java.time.LocalDateTime;

import lombok.Data;
import lombok.experimental.Accessors;

/**
 * 用户打开的消息列 Tab 行（t_user_opening_thread）
 */
@Data
@Accessors(chain = true)
public class UserOpeningThreadModel {
  private Long id;
  private Long userId;
  /** USER / GROUP（UserType 枚举名） */
  private String chatType;
  private Long threadId;
  /** 列表查询附带：该消息列是否有未读回复（关注者按已读游标计算；未关注恒为 false/null） */
  private Boolean unread;
  private Long createdUserId;
  private Long updatedUserId;
  private LocalDateTime createdTime;
  private LocalDateTime updatedTime;
  private Long spaceId;
}
