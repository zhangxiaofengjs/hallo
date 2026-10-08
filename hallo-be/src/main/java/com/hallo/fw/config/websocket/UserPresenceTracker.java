package com.hallo.fw.config.websocket;

import java.util.Map;
import java.util.Set;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.messaging.MessageHeaders;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.stereotype.Component;

import com.hallo.api.common.enums.UserStatus;
import com.hallo.fw.config.interceptor.JwtHandshakeInterceptor;
import com.hallo.fw.context.SpaceContext;
import com.hallo.fw.context.SpaceScope;
import com.hallo.fw.util.FWLogUtil;

import lombok.RequiredArgsConstructor;

/**
 * 用户在线状态的判定中枢：把「某个会话开始/结束」翻译成「用户上线/离线」，
 * 判定依据是 {@link UserSessionRegistry} 里的自有台账。
 * <p>
 * 粒度是 {@code (uid, space)} 而非 uid：该空间首个会话建才广播上线，最后一个结束才广播离线。
 * 入口方法都幂等，多信号源可直接上报。广播以 {@link UserStatusChangedEvent} 发布，
 * 发布时回放 {@link SpaceContext}（事件线程上上下文不会自动存在）。
 *
 * @author zhangxiaofeng
 */
@Component
@RequiredArgsConstructor
public class UserPresenceTracker {

  private final UserSessionRegistry sessionRegistry;

  private final ApplicationEventPublisher eventPublisher;

  /**
   * 会话建立：仅在该用户于<b>该空间</b>下的首个 session 建立时宣告上线
   */
  public void sessionOpened(String userUid, String sessionId, MessageHeaders headers) {
    // 须在入站 CONNECT 上取：attributes 只在入站 CONNECT 上齐全（ConnectedEvent 的 CONNECT_ACK 不带）；
    // 返回的是会话 attributes 活引用，切空间改写它即改写会话
    Map<String, Object> sessionAttributes = SimpMessageHeaderAccessor.getSessionAttributes(headers);
    Object rawScope = sessionAttributes == null ? null
        : sessionAttributes.get(JwtHandshakeInterceptor.SESSION_KEY_SPACE_SCOPE);
    SpaceScope scope = rawScope instanceof SpaceScope resolved ? resolved : null;
    boolean firstSession = sessionRegistry.addSession(userUid, sessionId, scope, sessionAttributes);

    FWLogUtil.info("WebSocket 会话建立: userUid=" + userUid + ", sessionId=" + sessionId
        + ", space=" + scope + ", 活跃会话=[" + describeSessions(userUid)
        + "], 该空间首个session=" + firstSession);

    if (firstSession) {
      publishStatus(userUid, scope, UserStatus.ONLINE);
    }
  }

  /**
   * 会话切空间：旧空间因此变空则宣告该空间离线，新空间因此从无到有则宣告该空间上线。
   * 同空间重复切换直接 no-op。
   */
  public void sessionMoved(String userUid, String sessionId, SpaceScope newScope) {
    UserSessionRegistry.MoveResult moved = sessionRegistry.moveSession(userUid, sessionId, newScope);
    if (moved == null) {
      return;
    }
    FWLogUtil.info("WebSocket 会话切空间: userUid=" + userUid + ", sessionId=" + sessionId
        + ", from=" + moved.oldScope() + ", to=" + newScope
        + ", 旧空间变空=" + moved.lastInOldSpace() + ", 新空间首个=" + moved.firstInNewSpace());
    if (moved.lastInOldSpace() && moved.oldScope() != null) {
      publishStatus(userUid, moved.oldScope(), UserStatus.OFFLINE);
    }
    if (moved.firstInNewSpace()) {
      publishStatus(userUid, newScope, UserStatus.ONLINE);
    }
  }

  /**
   * 会话结束
   */
  public void sessionClosed(String userUid, String sessionId) {
    SpaceScope scope = sessionRegistry.scopeOfSession(sessionId);
    boolean lastSession = sessionRegistry.removeSession(userUid, sessionId);
    FWLogUtil.info("WebSocket 会话结束: userUid=" + userUid + ", sessionId=" + sessionId
        + ", space=" + scope + ", 活跃会话=[" + describeSessions(userUid)
        + "], 该空间最后一个session=" + lastSession);

    if (lastSession) {
      publishStatus(userUid, scope, UserStatus.OFFLINE);
    }
  }

  private void publishStatus(String userUid, SpaceScope scope, UserStatus status) {
    if (scope == null) {
      // 拿不到空间就不发布：订阅方的查询与推送都按空间过滤，无空间时只会抛错或漏推
      FWLogUtil.warn("跳过无空间的在线状态广播: userUid=%s, status=%s", userUid, status);
      return;
    }
    SpaceContext.runWith(scope,
        () -> eventPublisher.publishEvent(new UserStatusChangedEvent(userUid, scope.spaceUid(), status)));
  }

  /**
   * 台账中该用户当前的 session id 列表，仅用于诊断：判定为「非首个 / 非最后一个」时，
   * 需要看清多出来的到底是真·多端连接，还是某条会话的结束信号没送到。
   */
  private String describeSessions(String userUid) {
    Set<String> sessions = sessionRegistry.getSessions(userUid);
    return sessions.isEmpty() ? "无" : String.join(",", sessions);
  }
}
