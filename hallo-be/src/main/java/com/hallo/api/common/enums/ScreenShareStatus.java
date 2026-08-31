package com.hallo.api.common.enums;

import com.fasterxml.jackson.annotation.JsonValue;

import lombok.Getter;

/**
 * 屏幕分享状态
 *
 * @author zhangxiaofeng
 * @create 2026年08月28日
 */
@Getter
public enum ScreenShareStatus {
  INVITING(0),
  SHARING(1),
  ENDED(2),
  REJECTED(3),
  MISSED(4),
  CANCELLED(5),
  BUSY(6);

  private final int value;

  ScreenShareStatus(int value) {
    this.value = value;
  }

  @JsonValue
  public int getValue() {
    return value;
  }

  public static ScreenShareStatus fromValue(Integer value) {
    if (value == null) {
      return null;
    }
    for (ScreenShareStatus s : values()) {
      if (s.value == value) {
        return s;
      }
    }
    return null;
  }
}