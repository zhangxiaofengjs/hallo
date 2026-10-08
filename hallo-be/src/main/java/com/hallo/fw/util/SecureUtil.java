package com.hallo.fw.util;

import java.security.SecureRandom;
import java.util.HexFormat;

/**
 * 安全随机工具。
 *
 * @author zhangxiaofeng
 */
public final class SecureUtil {

  private SecureUtil() {
  }

  /**
   * 生成指定字节数的随机十六进制串
   */
  public static String randomHex(int byteLength) {
    byte[] bytes = new byte[byteLength];
    new SecureRandom().nextBytes(bytes);
    return HexFormat.of().formatHex(bytes);
  }
}
