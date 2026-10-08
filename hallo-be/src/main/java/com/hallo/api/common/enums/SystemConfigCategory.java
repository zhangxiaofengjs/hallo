package com.hallo.api.common.enums;

import java.util.List;

public enum SystemConfigCategory {

  GENERAL("通用设置",
      SystemConfigKey.REGISTER_ALLOW,
      SystemConfigKey.MESSAGE_REACTIONS,
      SystemConfigKey.SPACE_MAX_USER_CREATED,
      SystemConfigKey.SPACE_DEFAULT_QUOTA_BYTES),

  STORAGE("存储设置",
      SystemConfigKey.FILE_UPLOAD_DIR,
      SystemConfigKey.FILE_MAX_SIZE,
      SystemConfigKey.FILE_RETAIN_DAYS),

  VOICE("通话设置",
      SystemConfigKey.WEBRTC_TURN_URL,
      SystemConfigKey.WEBRTC_TURN_USERNAME,
      SystemConfigKey.WEBRTC_TURN_CREDENTIAL,
      SystemConfigKey.WEBRTC_STUN_URLS),

  AI("AI设置",
      SystemConfigKey.AI_ENABLED,
      SystemConfigKey.AI_BASE_URL,
      SystemConfigKey.AI_API_KEY,
      SystemConfigKey.AI_MODEL,
      SystemConfigKey.AI_SYSTEM_PROMPT,
      SystemConfigKey.AI_MAX_CONTEXT_MESSAGES,
      SystemConfigKey.AI_TIMEOUT_SECONDS,
      SystemConfigKey.AI_TOOLS);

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
