package com.hallo.fw.config.websocket;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;

import com.hallo.fw.context.SpaceContext;
import com.hallo.fw.context.SpaceScope;
import com.hallo.fw.util.FWLogUtil;

import lombok.RequiredArgsConstructor;

/**
 * WebSocket/STOMP 消息推送组件：统一封装 {@link SimpMessagingTemplate} 与各推送目标地址，
 */
@Component
@RequiredArgsConstructor
public class WebSocketMessageTemplate {

  /** 公共广播目的地前缀 */
  private static final String TOPIC_PREFIX = "/topic/%s";

  private final SimpMessagingTemplate messagingTemplate;

  private final UserSessionRegistry sessionRegistry;

  /**
   * 推个人消息给单个用户的端，由 {@code target} 决定发到哪些空间下的会话。
   *
   * <p>
   * 必须逐 session 发：不带 session 头的 {@code convertAndSendToUser} 会展开给该用户的
   * <b>全部</b>会话，按空间过滤就失效了。CURRENT/OTHER 依赖 {@link SpaceContext}，
   * 没有上下文时宁漏不错（不发）。
   */
  public void sendUser(UserEndPoint endpoint, SpaceTarget target, String userUid, Object payload) {
    if (userUid == null) {
      return;
    }
    Set<String> sessionIds = switch (target) {
      case ALL -> sessionRegistry.getSessions(userUid);
      case CURRENT -> currentSpaceSessions(userUid);
      case OTHER -> otherSpaceSessions(userUid);
    };
    for (String sessionId : sessionIds) {
      Map<String, Object> headers = Map.of(SimpMessageHeaderAccessor.SESSION_ID_HEADER, sessionId);
      messagingTemplate.convertAndSendToUser(userUid, endpoint.getName(), payload, headers);
    }
  }

  /** 当前空间下的端；无 SpaceContext 或无会话时记日志并返回空集 */
  private Set<String> currentSpaceSessions(String userUid) {
    SpaceScope scope = SpaceContext.current();
    if (scope == null) {
      FWLogUtil.warn("sendUser 跳过：SpaceContext 为空 userUid=%s", userUid);
      return Set.of();
    }
    Set<String> sessionIds = sessionRegistry.sessionsOf(userUid, scope.spaceId());
    if (sessionIds.isEmpty()) {
      FWLogUtil.warn("sendUser 跳过：无活跃会话 userUid=%s spaceId=%s", userUid, scope.spaceId());
    }
    return sessionIds;
  }

  /** 不在当前空间的端；台账缺空间信息的会话跳过（宁漏不错） */
  private Set<String> otherSpaceSessions(String userUid) {
    SpaceScope scope = SpaceContext.current();
    if (scope == null) {
      return Set.of();
    }
    Set<String> sessionIds = new HashSet<>();
    for (String sessionId : sessionRegistry.getSessions(userUid)) {
      SpaceScope sessionScope = sessionRegistry.scopeOfSession(sessionId);
      if (sessionScope != null && !scope.spaceId().equals(sessionScope.spaceId())) {
        sessionIds.add(sessionId);
      }
    }
    return sessionIds;
  }

  /** 广播到公共频道 */
  public void sendPublic(PublicEndPoint endpoint, Object payload) {
    messagingTemplate.convertAndSend(TOPIC_PREFIX.formatted(endpoint.getName()), payload);
  }
}
