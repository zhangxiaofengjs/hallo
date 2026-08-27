package com.hallo.api.common.enums;

import com.fasterxml.jackson.annotation.JsonValue;

import lombok.Getter;

/**
 * 语音通话状态
 *
 * @author zhangxiaofeng
 * @create 2026年08月20日
 */
@Getter
public enum VoiceCallStatus {
  RINGING(0),
  CONNECTED(1),
  ENDED(2),
  REJECTED(3),
  MISSED(4),
  CANCELLED(5),
  BUSY(6);

  private final int value;

  VoiceCallStatus(int value) {
    this.value = value;
  }

  @JsonValue
  public int getValue() {
    return value;
  }

  public static VoiceCallStatus fromValue(Integer value) {
    if (value == null) {
      return null;
    }
    for (VoiceCallStatus s : values()) {
      if (s.value == value) {
        return s;
      }
    }
    return null;
  }
}
