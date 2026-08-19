package com.hallo.api.common.enums;

import java.util.List;

public enum SystemConfigCategory {

  GENERAL("通用设置", SystemConfigKey.REGISTER_ALLOW),

  STORAGE("存储设置",
      SystemConfigKey.FILE_UPLOAD_DIR,
      SystemConfigKey.FILE_MAX_SIZE,
      SystemConfigKey.FILE_RETAIN_DAYS);

  private final String value;
  private final List<SystemConfigKey> keys;

  SystemConfigCategory(String value, SystemConfigKey... keys) {
    this.value = value;
    this.keys = List.of(keys);
  }

  public String getCode() {
    return this.name().toLowerCase();
  }

  public String getValue() {
    return value;
  }

  public List<SystemConfigKey> getKeys() {
    return keys;
  }
}
