package com.hallo.api.common.enums;

import com.fasterxml.jackson.annotation.JsonValue;

/**
 * 消息已读状态枚举
 *
 * @author caochi
 */
public enum MessageReadStatus {
  UNREAD(0),
  READ(1);

  private final Integer value;

  MessageReadStatus(Integer value) {
    this.value = value;
  }

  @JsonValue
  public Integer getValue() {
    return this.value;
  }

  public static MessageReadStatus fromValue(int value) {
    for (MessageReadStatus status : MessageReadStatus.values()) {
      if (status.getValue().equals(value)) {
        return status;
      }
    }
    throw new IllegalArgumentException("Unknown MessageReadStatus: " + value);
  }
}
