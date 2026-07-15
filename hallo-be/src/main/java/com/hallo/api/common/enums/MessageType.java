package com.hallo.api.common.enums;

import com.fasterxml.jackson.annotation.JsonValue;

/**
 * 消息类型枚举
 *
 * @author zhouzhichao
 */
public enum MessageType {
  TEXT(0),
  IMAGE(1),
  FILE(2),
  VIDEO(3),
  AUDIO(4);

  private final Integer value;

  MessageType(Integer value) {
    this.value = value;
  }

  @JsonValue
  public Integer getValue() {
    return this.value;
  }

  public static MessageType fromValue(int value) {
    for (MessageType type : MessageType.values()) {
      if (type.getValue().equals(value)) {
        return type;
      }
    }
    throw new IllegalArgumentException("Unknown MessageType: " + value);
  }
}
