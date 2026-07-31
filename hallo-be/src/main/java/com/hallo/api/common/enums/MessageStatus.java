package com.hallo.api.common.enums;

import com.fasterxml.jackson.annotation.JsonValue;

/**
 * 消息状态枚举
 *
 * @author caochi
 */
public enum MessageStatus {
  NORMAL(0),
  RECALLED(1);

  private final Integer value;

  MessageStatus(Integer value) {
    this.value = value;
  }

  @JsonValue
  public Integer getValue() {
    return this.value;
  }

  public static MessageStatus fromValue(int value) {
    for (MessageStatus status : MessageStatus.values()) {
      if (status.getValue().equals(value)) {
        return status;
      }
    }
    throw new IllegalArgumentException("Unknown MessageStatus: " + value);
  }
}
