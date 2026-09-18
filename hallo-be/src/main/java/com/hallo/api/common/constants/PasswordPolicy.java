package com.hallo.api.common.constants;

import java.security.SecureRandom;

/**
 * 系统用户密码策略：新增用户初始密码 + 重置密码随机生成规则。
 */
public final class PasswordPolicy {

  /** 新增用户初始密码 */
  public static final String DEFAULT_PASSWORD = "123";

  /** 重置密码字符集（小写字母 + 数字） */
  public static final String RANDOM_PASSWORD_CHARS = "abcdefghijklmnopqrstuvwxyz0123456789";

  /** 重置密码长度 */
  public static final int RANDOM_PASSWORD_LENGTH = 6;

  private static final SecureRandom SECURE_RANDOM = new SecureRandom();

  private PasswordPolicy() {
  }

  /** 生成随机 6 位密码（小写字母 + 数字） */
  public static String generateRandomPassword() {
    StringBuilder password = new StringBuilder(RANDOM_PASSWORD_LENGTH);
    for (int i = 0; i < RANDOM_PASSWORD_LENGTH; i++) {
      password.append(RANDOM_PASSWORD_CHARS.charAt(SECURE_RANDOM.nextInt(RANDOM_PASSWORD_CHARS.length())));
    }
    return password.toString();
  }
}
