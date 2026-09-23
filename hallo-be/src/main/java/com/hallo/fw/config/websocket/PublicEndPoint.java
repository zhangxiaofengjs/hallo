package com.hallo.fw.config.websocket;

/**
 * 公共广播频道枚举，目的地为 /topic/{name}。
 */
public enum PublicEndPoint {
  SYSTEM_SHUTDOWN("system.shutdown");

  private final String name;

  PublicEndPoint(String name) {
    this.name = name;
  }

  public String getName() {
    return name;
  }
}
