package com.hallo.fw.config.websocket;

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
   * 推个人消息给单个用户<b>在当前空间下的那些端</b>：必须逐 session 发——
   * 不带 session 头的 {@code convertAndSendToUser} 会展开给该用户的<b>全部</b>会话，
   * 本空间的消息就漏到另一个空间的端上。空间取自 {@link SpaceContext}，没有就宁漏不错（不发）。
   */
  public void sendUser(UserEndPoint endpoint, String userUid, Object payload) {
    Long spaceId = SpaceContext.current() == null ? null : SpaceContext.requireSpaceId();
    if (spaceId == null) {
      FWLogUtil.warn("sendUser 跳过：SpaceContext 为空 userUid=%s", userUid);
      return;
    }
    Set<String> sessionIds = sessionRegistry.sessionsOf(userUid, spaceId);
    if (sessionIds.isEmpty()) {
      FWLogUtil.warn("sendUser 跳过：无活跃会话 userUid=%s spaceId=%s", userUid, spaceId);
      return;
    }
    for (String sessionId : sessionIds) {
      Map<String, Object> headers = Map.of(SimpMessageHeaderAccessor.SESSION_ID_HEADER, sessionId);
      messagingTemplate.convertAndSendToUser(userUid, endpoint.getName(), payload, headers);
    }
  }

  /**
   * 推给该用户<b>不在当前空间的那些端</b>：跨空间未读角标旁路。
   *
   * <p>
   * 正文推送 {@link #sendUser} 按同空间过滤，多端跨空间时其它空间的端收不到，
   * 角标需要反向过滤补上。payload 只带计数（spaceUid + 绝对值），无内容，不算串流。
   * 空间取自 {@link SpaceContext}（即消息所在空间），没有就宁漏不错（不发）。
   */
  public void sendUserOtherSpaces(UserEndPoint endpoint, String userUid, Object payload) {
    SpaceScope scope = SpaceContext.current();
    if (scope == null || userUid == null) {
      return;
    }
    Long msgSpaceId = scope.spaceId();
    Set<String> all = sessionRegistry.getSessions(userUid);
    if (all.isEmpty()) {
      return;
    }
    for (String sessionId : all) {
      SpaceScope s = sessionRegistry.scopeOfSession(sessionId);
      if (s == null || msgSpaceId.equals(s.spaceId())) {
        // 如果是当前space则不发
        continue;
      }
      Map<String, Object> headers = Map.of(SimpMessageHeaderAccessor.SESSION_ID_HEADER, sessionId);
      messagingTemplate.convertAndSendToUser(userUid, endpoint.getName(), payload, headers);
    }
  }

  /** 广播到公共频道 */
  public void sendPublic(PublicEndPoint endpoint, Object payload) {
    messagingTemplate.convertAndSend(TOPIC_PREFIX.formatted(endpoint.getName()), payload);
  }
}
