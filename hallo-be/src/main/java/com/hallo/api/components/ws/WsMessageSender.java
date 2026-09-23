package com.hallo.api.components.ws;

import java.util.Collection;
import java.util.List;

import org.springframework.stereotype.Component;

import com.hallo.api.common.dto.Message;
import com.hallo.fw.config.websocket.UserEndPoint;
import com.hallo.fw.config.websocket.WebSocketMessageTemplate;

import lombok.RequiredArgsConstructor;

/**
 * WebSocket/STOMP 消息推送组件：统一封装各推送目标地址。
 */
@Component
@RequiredArgsConstructor
public class WsMessageSender {

  private final WebSocketMessageTemplate webSocketMessageTemplate;

  /** 推送个人消息给单个用户。 */
  public void sendMessageEvent(String userUid, Message message) {
    webSocketMessageTemplate.sendUser(UserEndPoint.MESSAGE, userUid, message);
  }

  /** 推送个人消息给多个用户。 */
  public void sendMessageEvent(Collection<String> userUids, Message message) {
    for (String userUid : userUids) {
      sendMessageEvent(userUid, message);
    }
  }

  /** 推送事件给单个用户。 */
  public void sendUserEvent(String userUid, Object payload) {
    webSocketMessageTemplate.sendUser(UserEndPoint.EVENTS, userUid, payload);
  }

  /** 推送事件给多个用户。 */
  public void sendUserEvent(List<String> userUids, Object payload) {
    for (String userUid : userUids) {
      sendUserEvent(userUid, payload);
    }
  }

  /** 推送语音通话信令给单个用户。 */
  public void sendVoiceEvent(String userUid, Object payload) {
    webSocketMessageTemplate.sendUser(UserEndPoint.VOICE, userUid, payload);
  }

  /** 推送屏幕分享信令给单个用户。 */
  public void sendScreenShareEvent(String userUid, Object payload) {
    webSocketMessageTemplate.sendUser(UserEndPoint.SCREEN_SHARE, userUid, payload);
  }
}
