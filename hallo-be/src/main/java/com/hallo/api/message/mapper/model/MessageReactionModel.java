package com.hallo.api.message.mapper.model;

import com.hallo.api.common.enums.UserType;

import lombok.Data;

/**
 * 消息表情反应行（写入实体 / 按 消息+表情 聚合的统计行）
 */
@Data
public class MessageReactionModel {
  private Long userId;
  private UserType chatType;
  private Long messageId;
  private String reaction;
  private String nickname;
  private Long createdUserId;
  private Long updatedUserId;
  private Long spaceId;
}
