package com.hallo.api.common.constants;

import java.security.SecureRandom;

/**
 * 系统用户密码策略：新增用户初始密码 + 重置密码随机生成规则。
 */
public final class PasswordPolicy {

  /** 随机密码字符集（小写字母 + 数字） */
  public static final String RANDOM_PASSWORD_CHARS = "abcdefghijklmnopqrstuvwxyz0123456789";

  /** 随机密码长度 */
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

  /** 校验是否为合法随机密码（长度 + 字符集均符合规则） */
  public static boolean isValidRandomPassword(String password) {
    if (password == null || password.length() != RANDOM_PASSWORD_LENGTH) {
      return false;
    }
    for (int i = 0; i < password.length(); i++) {
      if (RANDOM_PASSWORD_CHARS.indexOf(password.charAt(i)) < 0) {
        return false;
      }
    }
    return true;
  }
}
