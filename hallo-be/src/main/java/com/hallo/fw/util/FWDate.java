package com.hallo.fw.util;

import java.time.LocalDateTime;
import java.time.ZoneId;

public class FWDate {

  /**
   * LocalDateTime → epoch 毫秒（使用 JVM 系统默认时区）
   *
   * @param dt
   * @return
   */
  public static Long toEpochMs(LocalDateTime dt) {
    if (dt == null)
      return null;
    return dt.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
  }
}
