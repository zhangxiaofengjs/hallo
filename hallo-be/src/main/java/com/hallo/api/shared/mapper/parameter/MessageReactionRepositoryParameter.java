package com.hallo.api.shared.mapper.parameter;

import java.util.List;

import com.hallo.api.common.enums.UserType;

import lombok.Data;

/**
 * 消息表情反应查询参数
 */
@Data
public class MessageReactionRepositoryParameter {
  private List<Long> messageIds;
  private UserType chatType;
  private Long userId;
}
