package com.hallo.api.webhook.util;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.HexFormat;

/**
 * webhook 令牌工具：生成明文令牌、计算存储用 SHA-256 哈希
 *
 * @author zhangxiaofeng
 */
public final class WebhookTokenUtil {

  private static final SecureRandom RANDOM = new SecureRandom();

  private WebhookTokenUtil() {
  }

  /**
   * 生成 32 字节随机令牌，hex 编码 64 字符（明文，仅在签发时返回一次）
   */
  public static String generateToken() {
    byte[] bytes = new byte[32];
    RANDOM.nextBytes(bytes);
    return HexFormat.of().formatHex(bytes);
  }

  /**
   * 计算令牌的 SHA-256 哈希（hex 64 字符），用于入库存储
   */
  public static String hashToken(String rawToken) {
    try {
      MessageDigest digest = MessageDigest.getInstance("SHA-256");
      return HexFormat.of().formatHex(digest.digest(rawToken.getBytes(StandardCharsets.UTF_8)));
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException("加密算法不可用", e);
    }
  }
}
