package com.hallo.fw.config.websocket;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.messaging.MessageHeaders;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;

import com.hallo.fw.config.interceptor.JwtHandshakeInterceptor;
import com.hallo.fw.context.SpaceScope;

/**
 * 会话切空间的上下线广播：旧空间因此变空发 OFFLINE，新空间因此从无到有发 ONLINE。
 */
class UserPresenceTrackerSessionMovedTest {

  private final SpaceScope scopeA = new SpaceScope(10L, "SA");
  private final SpaceScope scopeB = new SpaceScope(20L, "SB");

  /** 按入站 CONNECT 的真实姿势造消息头：sessionId + 握手写入的空间 */
  private static MessageHeaders headers(String sessionId, SpaceScope scope) {
    StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.CONNECT);
    accessor.setSessionId(sessionId);
    accessor.setSessionAttributes(Map.of(JwtHandshakeInterceptor.SESSION_KEY_SPACE_SCOPE, scope));
    return accessor.getMessageHeaders();
  }

  @Test
  void sessionMoved_publishesOfflineForEmptiedOldSpaceAndOnlineForNewSpace() {
    UserSessionRegistry registry = new UserSessionRegistry();
    ApplicationEventPublisher publisher = mock(ApplicationEventPublisher.class);
    UserPresenceTracker tracker = new UserPresenceTracker(registry, publisher);
    tracker.sessionOpened("U1", "sess-1", headers("sess-1", scopeA));

    tracker.sessionMoved("U1", "sess-1", scopeB);

    // 建连时旧空间首个发 ONLINE，切空间时旧空间变空发 OFFLINE、新空间首个发 ONLINE
    verify(publisher, times(3)).publishEvent(any(Object.class));
  }

  @Test
  void sessionMoved_publishesNothingWhenBothSpacesUnchanged() {
    UserSessionRegistry registry = new UserSessionRegistry();
    ApplicationEventPublisher publisher = mock(ApplicationEventPublisher.class);
    UserPresenceTracker tracker = new UserPresenceTracker(registry, publisher);
    tracker.sessionOpened("U1", "sess-1", headers("sess-1", scopeA));
    tracker.sessionOpened("U1", "sess-2", headers("sess-2", scopeA));
    tracker.sessionOpened("U1", "sess-3", headers("sess-3", scopeB));

    // A 还剩 sess-2 不变空，B 已有 sess-3 非首个：切空间本身不产生广播
    tracker.sessionMoved("U1", "sess-1", scopeB);

    // 只有建连时 A 首个、B 首个各一次 ONLINE
    verify(publisher, times(2)).publishEvent(any(Object.class));
  }
}
