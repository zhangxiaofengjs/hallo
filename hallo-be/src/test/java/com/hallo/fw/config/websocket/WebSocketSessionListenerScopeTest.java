package com.hallo.fw.config.websocket;

import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import java.security.Principal;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.messaging.Message;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.web.socket.messaging.SessionConnectEvent;

import com.hallo.fw.config.interceptor.JwtHandshakeInterceptor;
import com.hallo.fw.context.SpaceScope;

/**
 * 会话建立时必须从 session attributes 里取到空间。
 *
 * <p>
 * 本测试按框架的真实姿势造消息：{@code StompSubProtocolHandler.handleMessageFromClient} 是在
 * 把入站 CONNECT 消息投进 clientInboundChannel <b>之前</b>，对这条消息调用
 * {@code setSessionAttributes(session.getAttributes())}，随后用<b>同一条</b>消息发布
 * {@link SessionConnectEvent}——属性在这里取得到。
 *
 * <p>
 * 因此事件必须是 {@link SessionConnectEvent}，不能换成框架另一个「会话建立」事件
 * {@link org.springframework.web.socket.messaging.SessionConnectedEvent}：后者带的是 broker
 * 为回 ack 新建的 CONNECT_ACK 消息，{@code SimpleBrokerMessageHandler} 用
 * {@code SimpMessageHeaderAccessor.create(CONNECT_ACK)} 新造 accessor，只填 sessionId /
 * Principal / simpConnectMessage / simpHeartbeat，从不带 session attributes，在它上面取恒为
 * null。{@code WebSocketSessionListener#handleConnect} 的参数类型就是这条约束的守卫：改动
 * 它会让本测试无法编译。
 *
 * <p>
 * scope 为 null 会让 {@link UserSessionRegistry#addSession} 在空值守卫处直接返回 false：
 * 会话不进台账，之后 {@code sessionsOf} 恒为空，该用户的所有个人推送（消息回显、事件、
 * 语音信令）全部被静默跳过，「首个会话」判定也恒为 false，好友永远看不到他上线。
 */
class WebSocketSessionListenerScopeTest {

  private static final String UID = "U1";
  private static final String SESSION_ID = "s1";

  @Test
  void connectResolvesScopeFromSessionAttributes() {
    SpaceScope scope = new SpaceScope(4L, "space-uid");
    UserPresenceTracker tracker = mock(UserPresenceTracker.class);

    // 与 JwtHandshakeInterceptor.beforeHandshake 一致：空间写进握手属性
    Map<String, Object> handshakeAttributes =
        Map.of(JwtHandshakeInterceptor.SESSION_KEY_SPACE_SCOPE, scope);

    // 与 StompSubProtocolHandler.handleMessageFromClient 一致：在入站 CONNECT 消息上补
    // sessionId / session attributes / Principal，再交给事件
    StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.CONNECT);
    accessor.setSessionId(SESSION_ID);
    accessor.setSessionAttributes(handshakeAttributes);
    Principal user = () -> UID;
    accessor.setUser(user);
    Message<byte[]> message = MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());

    new WebSocketSessionListener(tracker).handleConnect(new SessionConnectEvent(this, message, user));

    // sessionId 外显传入，attributes / 空间由 sessionOpened 内从消息头解析
    verify(tracker).sessionOpened(eq(UID), eq(SESSION_ID), eq(message.getHeaders()));
  }
}
