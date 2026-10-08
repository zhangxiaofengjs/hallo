package com.hallo.fw.config.websocket;

import org.springframework.context.event.EventListener;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.messaging.SessionConnectEvent;
import org.springframework.web.socket.messaging.SessionDisconnectEvent;

import com.hallo.fw.util.FWLogUtil;

import lombok.RequiredArgsConstructor;

/**
 * Spring 会话事件的适配器：把「会话建立 / 断开」解成「谁、哪个会话」后交给
 * {@link UserPresenceTracker} 判定上下线。
 * <p>
 * 只处理框架自己发布的两种事件：
 * <ul>
 * <li>{@link SessionConnectEvent}——收到客户端的 CONNECT 帧，会话建立；</li>
 * <li>{@link SessionDisconnectEvent}——传输层上报了关闭。</li>
 * </ul>
 * STOMP DISCONNECT 帧框架不发事件，走
 * {@link com.hallo.fw.config.interceptor.StompDisconnectInterceptor}；
 * 本类只解事件，首/末会话判定在 {@link UserPresenceTracker}。
 * <p>
 * {@link SessionDisconnectEvent} 仅传输层上报关闭时才有（SockJS xhr_streaming 不上报），
 * 故会话结束需多信号源、移除须幂等。
 *
 * @author zhangxiaofeng
 */
@Component
@RequiredArgsConstructor
public class WebSocketSessionListener {

  private final UserPresenceTracker presenceTracker;

  /**
   * 会话建立
   */
  @EventListener
  public void handleConnect(SessionConnectEvent event) {
    // Principal 来源：JwtHandshakeInterceptor 握手验 JWT 后把 User 写入 session attributes，
    // StompAuthChannelInterceptor.preSend 据此逐帧补 accessor.setUser(uid)，框架据此发布事件
    String userUid = event.getUser() == null ? null : event.getUser().getName();
    String sessionId = SimpMessageHeaderAccessor.getSessionId(event.getMessage().getHeaders());
    if (userUid == null) {
      // 留痕以区分「没发 CONNECT 就丢弃传输层连接」（良性）与「发了 CONNECT 但 Principal 为空」（故障）
      FWLogUtil.warn("WebSocket 会话建立但无法解析用户身份: sessionId=" + sessionId);
      return;
    }

    presenceTracker.sessionOpened(userUid, sessionId, event.getMessage().getHeaders());
  }

  /**
   * 会话断开（传输层上报）
   */
  @EventListener
  public void handleDisconnect(SessionDisconnectEvent event) {
    String userUid = event.getUser() == null ? null : event.getUser().getName();
    String sessionId = SimpMessageHeaderAccessor.getSessionId(event.getMessage().getHeaders());
    if (userUid == null) {
      FWLogUtil.warn("WebSocket 会话断开但无法解析用户身份: sessionId=" + sessionId);
      return;
    }

    // 空间由台账按 sessionId 反查，无需消息头
    presenceTracker.sessionClosed(userUid, sessionId);
  }
}
