package com.hallo.api.common.enums;

import com.fasterxml.jackson.annotation.JsonValue;

/**
 * 消息内容片段类型枚举
 *
 * @author shenshijia
 * @date 2026/08/04
 */
public enum MessageSegmentType {

  TEXT("text"),
  IMAGE("image"),
  FILE("file"),
  MENTION("mention"),
  MENTION_ALL("mention-all"),
  CODE("code"),
  LINK("link"),
  ANNOUNCEMENT("announcement"),
  NOTICE("notice"),
  MARKDOWN("markdown");

  private final String value;

  MessageSegmentType(String value) {
    this.value = value;
  }

  @JsonValue
  public String getValue() {
    return value;
  }

  public static MessageSegmentType fromValue(String value) {
    for (MessageSegmentType t : values()) {
      if (t.value.equals(value)) {
        return t;
      }
    }
    throw new IllegalArgumentException("Unknown MessageSegmentType: " + value);
  }
}
