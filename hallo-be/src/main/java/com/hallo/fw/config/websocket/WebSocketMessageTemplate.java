package com.hallo.fw.config.websocket;

import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

/**
 * WebSocket/STOMP 消息推送组件：统一封装 {@link SimpMessagingTemplate} 与各推送目标地址，
 */
@Component
@RequiredArgsConstructor
public class WebSocketMessageTemplate {

  /** 用户消息频道 */
  private static final String USER_PREFIX = "/user/%s/%s";
  /** 公共广播目的地前缀 */
  private static final String TOPIC_PREFIX = "/topic/%s";

  private final SimpMessagingTemplate messagingTemplate;

  /** 推送个人消息给单个用户 */
  public void sendUser(UserEndPoint endpoint, String userUid, Object payload) {
    messagingTemplate.convertAndSend(USER_PREFIX.formatted(userUid, endpoint.getName()), payload);
  }

  /** 广播到公共频道 */
  public void sendPublic(PublicEndPoint endpoint, Object payload) {
    messagingTemplate.convertAndSend(TOPIC_PREFIX.formatted(endpoint.getName()), payload);
  }
}
