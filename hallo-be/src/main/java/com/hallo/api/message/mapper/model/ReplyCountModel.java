package com.hallo.api.message.mapper.model;

import lombok.Data;

/**
 * 根消息回复数统计行
 */
@Data
public class ReplyCountModel {
  private Long rootId;
  private Integer replyCount;
}
