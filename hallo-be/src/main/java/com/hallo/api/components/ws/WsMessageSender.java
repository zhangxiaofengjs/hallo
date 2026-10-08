package com.hallo.api.components.ws;

import java.util.Collection;
import java.util.List;

import org.springframework.stereotype.Component;

import com.hallo.api.common.dto.Message;
import com.hallo.fw.config.websocket.UserEndPoint;
import com.hallo.fw.config.websocket.WebSocketMessageTemplate;

import lombok.RequiredArgsConstructor;

/**
 * WebSocket/STOMP 消息推送组件：统一封装各推送目标地址，只做传输，不做业务决策。
 *
 * <p>
 * 发什么、什么时候发由调用方（api 层）决定，本类只按空间过滤透传。
 */
@Component
@RequiredArgsConstructor
public class WsMessageSender {

  private final WebSocketMessageTemplate webSocketMessageTemplate;

  /** 推送个人消息给单个用户；userUid 为空时忽略。 */
  public void sendMessageEvent(String userUid, Message message) {
    if (userUid == null) {
      return;
    }
    webSocketMessageTemplate.sendUser(UserEndPoint.MESSAGE, userUid, message);
  }

  /** 推送个人消息给多个用户；集合为空时忽略。 */
  public void sendMessageEvent(Collection<String> userUids, Message message) {
    if (userUids == null) {
      return;
    }
    for (String userUid : userUids) {
      sendMessageEvent(userUid, message);
    }
  }

  /** 推送事件给单个用户；userUid 为空时忽略。 */
  public void sendUserEvent(String userUid, Object payload) {
    if (userUid == null) {
      return;
    }
    webSocketMessageTemplate.sendUser(UserEndPoint.EVENTS, userUid, payload);
  }

  /** 推送事件给多个用户；集合为空时忽略。 */
  public void sendUserEvent(List<String> userUids, Object payload) {
    if (userUids == null) {
      return;
    }
    for (String userUid : userUids) {
      sendUserEvent(userUid, payload);
    }
  }

  /**
   * 推事件给该用户不在当前空间的那些端（跨空间旁路传输原语）。
   *
   * <p>
   * 何时调用、payload 装什么由调用方决定，这里只做反向空间过滤。
   */
  public void sendUserEventOtherSpaces(String userUid, Object payload) {
    if (userUid == null) {
      return;
    }
    webSocketMessageTemplate.sendUserOtherSpaces(UserEndPoint.EVENTS, userUid, payload);
  }

  /** 推送语音通话信令给单个用户；userUid 为空时忽略。 */
  public void sendVoiceEvent(String userUid, Object payload) {
    if (userUid == null) {
      return;
    }
    webSocketMessageTemplate.sendUser(UserEndPoint.VOICE, userUid, payload);
  }

  /** 推送屏幕分享信令给单个用户；userUid 为空时忽略。 */
  public void sendScreenShareEvent(String userUid, Object payload) {
    if (userUid == null) {
      return;
    }
    webSocketMessageTemplate.sendUser(UserEndPoint.SCREEN_SHARE, userUid, payload);
  }
}
