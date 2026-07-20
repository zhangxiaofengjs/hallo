package com.hallo.api.user.dto;

import java.time.LocalDateTime;

import lombok.Data;
import lombok.experimental.Accessors;

/**
 * 联系人消息统计信息（未读数+最后消息时间）
 */
@Data
@Accessors(chain = true)
public class UserMessageInfo {
  private Integer contactId;
  private Integer unread;
  private LocalDateTime lastMessageTime;
}
