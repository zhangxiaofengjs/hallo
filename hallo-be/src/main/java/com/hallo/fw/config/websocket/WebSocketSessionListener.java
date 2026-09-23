package com.hallo.fw.config.websocket;

import java.security.Principal;

import org.springframework.context.event.EventListener;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.messaging.AbstractSubProtocolEvent;
import org.springframework.web.socket.messaging.SessionConnectedEvent;
import org.springframework.web.socket.messaging.SessionDisconnectEvent;

import com.hallo.fw.util.FWLogUtil;

import lombok.RequiredArgsConstructor;

/**
 * Spring 会话事件的适配器：把「会话建立 / 断开」解成「谁、哪个会话」后交给
 * {@link UserPresenceTracker} 判定上下线。
 * <p>
 * 只处理框架自己发布的两种事件：
 * <ul>
 *   <li>{@link SessionConnectedEvent}——会话建立；</li>
 *   <li>{@link SessionDisconnectEvent}——传输层上报了关闭。</li>
 * </ul>
 * 第三类信号——客户端主动发来的 STOMP DISCONNECT 帧——不经由本类：框架对这类帧不发任何
 * 会话事件，由 {@link com.hallo.fw.config.interceptor.StompDisconnectInterceptor} 在同一层
 * 内直接调用判定组件。
 * <p>
 * 本类只负责「解事件」，首个 / 最后一个会话的判定与台账都在 {@link UserPresenceTracker} 一侧。
 * <p>
 * 注意 {@link SessionDisconnectEvent} 只在传输层上报了关闭时才会发布。SockJS 的
 * xhr_streaming 传输不上报，所以它不是会话结束的唯一依据——这正是台账必须支持多信号源、
 * 且移除操作必须幂等的原因。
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
  public void handleConnect(SessionConnectedEvent event) {
    String userUid = resolveUid(event.getUser());
    if (userUid == null) {
      // 与断开路径对称地留痕：没有这行就无法区分「压根没发过 CONNECT」（SockJS 传输层
      // 建了连接又被丢弃，属良性）与「发了 CONNECT 但 Principal 为空」（真故障）
      FWLogUtil.info("WebSocket 会话建立但无法解析用户身份: sessionId=" + sessionId(event));
      return;
    }

    presenceTracker.sessionOpened(userUid, sessionId(event));
  }

  /**
   * 会话断开（传输层上报）
   */
  @EventListener
  public void handleDisconnect(SessionDisconnectEvent event) {
    String userUid = resolveUid(event.getUser());
    if (userUid == null) {
      FWLogUtil.info("WebSocket 会话断开但无法解析用户身份: sessionId=" + sessionId(event));
      return;
    }

    presenceTracker.sessionClosed(userUid, sessionId(event));
  }

  /** 解析会话归属的用户 uid；未认证的会话返回 null */
  private String resolveUid(Principal user) {
    return user == null ? null : user.getName();
  }

  /**
   * 取会话 id。与 {@code DefaultSimpUserRegistry} 一致地从消息头读取——
   * {@link SessionConnectedEvent} 并没有直接的 getSessionId()。
   */
  private String sessionId(AbstractSubProtocolEvent event) {
    return SimpMessageHeaderAccessor.getSessionId(event.getMessage().getHeaders());
  }
}
