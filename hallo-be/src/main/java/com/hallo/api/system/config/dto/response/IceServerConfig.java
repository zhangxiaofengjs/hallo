package com.hallo.api.system.config.dto.response;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * WebRTC ICE 服务器配置（返回给前端构建 RTCPeerConnection iceServers）
 *
 * <p>由 SystemConfig 中的 webrtc.* 键组装：webrtc.turn-url 生成 stun/turn 地址，
 * webrtc.stun-urls 透传公网备选 STUN。username/credential 为空时序列化省略，
 * 与浏览器 RTCIceServer 的可选字段对齐。
 *
 * @param urls      服务器地址（stun:/turn: 前缀完整 URL）
 * @param username  TURN 用户名（STUN 项为 null）
 * @param credential TURN 密码（STUN 项为 null）
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record IceServerConfig(String urls, String username, String credential) {

  public static IceServerConfig stun(String url) {
    return new IceServerConfig(url, null, null);
  }

  public static IceServerConfig turn(String url, String username, String credential) {
    return new IceServerConfig(url, username, credential);
  }
}
