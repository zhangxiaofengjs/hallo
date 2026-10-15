package com.hallo.api.common.enums;

/**
 * 系统配置枚举
 */
public enum SystemConfigKey {

  REGISTER_ALLOW("register.allow", "允许用户自注册", SystemConfigKey.EDIT_TYPE_BOOLEAN),
  FILE_UPLOAD_DIR("file.upload-dir", "文件上传根目录", SystemConfigKey.EDIT_TYPE_PATH, true),
  FILE_MAX_SIZE("file.max-size", "最大文件大小(默认100MB)", SystemConfigKey.EDIT_TYPE_FILE_SIZE),
  FILE_RETAIN_DAYS("file.retain-days", "文件保留天数", SystemConfigKey.EDIT_TYPE_INTEGER),
  WEBRTC_TURN_URL("webrtc.turn-url", "TURN 服务器地址(host:port，留空则只用公网 STUN)", SystemConfigKey.EDIT_TYPE_TEXT),
  WEBRTC_TURN_USERNAME("webrtc.turn-username", "TURN 用户名", SystemConfigKey.EDIT_TYPE_TEXT),
  WEBRTC_TURN_CREDENTIAL("webrtc.turn-credential", "TURN 密码", SystemConfigKey.EDIT_TYPE_TEXT),
  WEBRTC_STUN_URLS("webrtc.stun-urls", "备选公网 STUN(逗号分隔，可留空)", SystemConfigKey.EDIT_TYPE_TEXT),
  AI_ENABLED("ai.enabled", "是否启用 AI 机器人功能", SystemConfigKey.EDIT_TYPE_BOOLEAN),
  AI_BASE_URL("ai.base-url", "OpenAI 兼容接口地址, 注意不需要带v1(如 http://127.0.0.1:8080)", SystemConfigKey.EDIT_TYPE_TEXT),
  AI_API_KEY("ai.api-key", "接口密钥(本地 llama.cpp 可留空)", SystemConfigKey.EDIT_TYPE_TEXT),
  AI_MODEL("ai.model", "模型名称", SystemConfigKey.EDIT_TYPE_TEXT),
  AI_SYSTEM_PROMPT("ai.system-prompt", "系统提示词", SystemConfigKey.EDIT_TYPE_TEXT),
  AI_MAX_CONTEXT_MESSAGES("ai.max-context-messages", "携带历史消息条数(默认20)", SystemConfigKey.EDIT_TYPE_INTEGER),
  AI_TIMEOUT_SECONDS("ai.timeout-seconds", "请求超时秒数(默认60)", SystemConfigKey.EDIT_TYPE_NUMBER),
  AI_TOOLS("ai.tools", "AI 工具 API 定义", SystemConfigKey.EDIT_TYPE_LONG_TEXT),
  /** 机器人头像：值存于机器人用户记录（avatar 列），非 system_config 行，仅借枚举统一键/文案/类型 */
  AI_BOT_AVATAR("ai.bot-avatar", "机器人头像", SystemConfigKey.EDIT_TYPE_AVATAR),
  MESSAGE_REACTIONS("message.reactions", "消息可配置的表情反应集合(逗号分隔)", SystemConfigKey.EDIT_TYPE_TEXT),
  SPACE_MAX_USER_CREATED("space.max-user-created", "单个用户最多可自建空间数", SystemConfigKey.EDIT_TYPE_INTEGER),
  SPACE_DEFAULT_QUOTA_BYTES("space.default-quota-bytes", "空间默认分配大小(默认10GB)", SystemConfigKey.EDIT_TYPE_FILE_SIZE);

  public static final String EDIT_TYPE_BOOLEAN = "boolean";
  public static final String EDIT_TYPE_INTEGER = "integer";
  public static final String EDIT_TYPE_NUMBER = "number";
  public static final String EDIT_TYPE_PATH = "path";
  public static final String EDIT_TYPE_TEXT = "text";
  public static final String EDIT_TYPE_LONG_TEXT = "long_text";
  public static final String EDIT_TYPE_AVATAR = "avatar";
  public static final String EDIT_TYPE_FILE_SIZE = "file_size";

  private final String key;
  private final String comment;
  private final String editType;
  /** 必填：更新时不允许留空（默认 false，即允许留空） */
  private final boolean required;

  SystemConfigKey(String key, String comment, String editType) {
    this(key, comment, editType, false);
  }

  SystemConfigKey(String key, String comment, String editType, boolean required) {
    this.key = key;
    this.comment = comment;
    this.editType = editType;
    this.required = required;
  }

  public String getKey() {
    return key;
  }

  public String getComment() {
    return comment;
  }

  public String getEditType() {
    return editType;
  }

  public boolean isRequired() {
    return required;
  }

  public static SystemConfigKey of(String key) {
    for (SystemConfigKey configKey : values()) {
      if (configKey.key.equals(key)) {
        return configKey;
      }
    }
    return null;
  }
}
