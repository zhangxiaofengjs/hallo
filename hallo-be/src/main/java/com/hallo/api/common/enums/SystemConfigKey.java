package com.hallo.api.common.enums;

/**
 * 系统配置枚举
 */
public enum SystemConfigKey {

  REGISTER_ALLOW("register.allow", "允许用户自注册", SystemConfigKey.EDIT_TYPE_BOOLEAN),
  FILE_UPLOAD_DIR("file.upload-dir", "文件上传根目录", SystemConfigKey.EDIT_TYPE_PATH),
  FILE_MAX_SIZE("file.max-size", "最大文件大小(默认100MB)", SystemConfigKey.EDIT_TYPE_NUMBER),
  FILE_RETAIN_DAYS("file.retain-days", "文件保留天数", SystemConfigKey.EDIT_TYPE_INTEGER),
  WEBRTC_TURN_URL("webrtc.turn-url", "TURN 服务器地址(host:port，留空则只用公网 STUN)", SystemConfigKey.EDIT_TYPE_TEXT),
  WEBRTC_TURN_USERNAME("webrtc.turn-username", "TURN 用户名", SystemConfigKey.EDIT_TYPE_TEXT),
  WEBRTC_TURN_CREDENTIAL("webrtc.turn-credential", "TURN 密码", SystemConfigKey.EDIT_TYPE_TEXT),
  WEBRTC_STUN_URLS("webrtc.stun-urls", "备选公网 STUN(逗号分隔，可留空)", SystemConfigKey.EDIT_TYPE_TEXT);

  public static final String EDIT_TYPE_BOOLEAN = "boolean";
  public static final String EDIT_TYPE_INTEGER = "integer";
  public static final String EDIT_TYPE_NUMBER = "number";
  public static final String EDIT_TYPE_PATH = "path";
  public static final String EDIT_TYPE_TEXT = "text";

  private final String key;
  private final String comment;
  private final String editType;

  SystemConfigKey(String key, String comment, String editType) {
    this.key = key;
    this.comment = comment;
    this.editType = editType;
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

  public static SystemConfigKey of(String key) {
    for (SystemConfigKey configKey : values()) {
      if (configKey.key.equals(key)) {
        return configKey;
      }
    }
    return null;
  }
}
