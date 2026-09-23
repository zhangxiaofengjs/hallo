package com.hallo.fw.config.websocket;

/**
 *
 * @author zhangxiaofeng
 * @date 2026/09/18
 */
public enum UserEndPoint {
  MESSAGE("message"), // 聊天消息
  EVENTS("events"), // 用户事件
  VOICE("voice"), // 语音通话
  SCREEN_SHARE("screenshare") // 屏幕共享
  ;

  private String name;

  UserEndPoint(String name) {
    this.name = name;
  }

  public String getName() {
    return name;
  }
}
