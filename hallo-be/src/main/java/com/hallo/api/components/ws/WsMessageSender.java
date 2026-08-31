package com.hallo.api.components.ws;

import java.util.Collection;

import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;

import com.hallo.api.common.dto.Message;

import lombok.RequiredArgsConstructor;

/**
 * WebSocket/STOMP 消息推送组件：统一封装 {@link SimpMessagingTemplate} 与各推送目标地址，
 */
@Component
@RequiredArgsConstructor
public class WsMessageSender {

  /** 用户个人消息频道 */
  private static final String USER_MESSAGE_DEST = "/user/%s/message";
  /** 用户事件频道 */
  private static final String USER_EVENTS_DEST = "/user/%s/events";
  /** 用户输入状态频道 */
  private static final String USER_TYPING_DEST = "/user/%s/typing";
  /** 语音通话信令频道 */
  private static final String USER_VOICE_DEST = "/user/%s/voice";
  /** 屏幕分享信令频道 */
  private static final String USER_SCREEN_SHARE_DEST = "/user/%s/screenshare";
  /** 公共广播频道 */
  private static final String TOPIC_PUBLIC_DEST = "/topic/public";

  private final SimpMessagingTemplate messagingTemplate;

  /** 推送个人消息给单个用户 */
  public void sendMessageToUser(String userUid, Message message) {
    messagingTemplate.convertAndSend(USER_MESSAGE_DEST.formatted(userUid), message);
  }

  /** 推送语音通话信令给单个用户 */
  public void sendVoiceToUser(String userUid, Object payload) {
    messagingTemplate.convertAndSend(USER_VOICE_DEST.formatted(userUid), payload);
  }

  /** 推送屏幕分享信令给单个用户 */
  public void sendShareToUser(String userUid, Object payload) {
    messagingTemplate.convertAndSend(USER_SCREEN_SHARE_DEST.formatted(userUid), payload);
  }

  /** 推送个人消息给多个用户 */
  public void sendMessageToUsers(Collection<String> userUids, Message message) {
    for (String userUid : userUids) {
      sendMessageToUser(userUid, message);
    }
  }

  /** 推送事件给单个用户 */
  public void sendEventToUser(String userUid, Object payload) {
    messagingTemplate.convertAndSend(USER_EVENTS_DEST.formatted(userUid), payload);
  }

  /** 推送用户输入状态提示 */
  public void sendTyping(String userUid, Object payload) {
    messagingTemplate.convertAndSend(USER_TYPING_DEST.formatted(userUid), payload);
  }

  /** 广播到公共频道 */
  public void broadcast(Object payload) {
    messagingTemplate.convertAndSend(TOPIC_PUBLIC_DEST, payload);
  }
}
