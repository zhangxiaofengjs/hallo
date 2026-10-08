package com.hallo.fw.exception;

import java.security.Principal;
import java.util.HashMap;
import java.util.Map;

import org.springframework.messaging.handler.annotation.MessageExceptionHandler;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.web.bind.annotation.ControllerAdvice;

import com.hallo.api.common.enums.UserEventType;
import com.hallo.api.components.ws.WsMessageSender;
import com.hallo.fw.config.interceptor.JwtHandshakeInterceptor;
import com.hallo.fw.context.SpaceContext;
import com.hallo.fw.context.SpaceScope;
import com.hallo.fw.util.FWLogUtil;

import lombok.RequiredArgsConstructor;

/**
 * WebSocket / STOMP {@code @MessageMapping} 全局异常兜底。
 *
 * <p>
 * HTTP 走 {@link GlobalExceptionHandler}；STOMP 不经过
 * {@code @RestControllerAdvice}，
 * 需用 {@link MessageExceptionHandler}。Controller 内已捕获的异常不会进入本类。
 */
@ControllerAdvice
@RequiredArgsConstructor
public class WsExceptionHandler {

  private static final String SERVER_PREFIX = "/server/";

  private final WsMessageSender wsMessageSender;

  @MessageExceptionHandler(BizException.class)
  public void handleBizException(BizException ex, SimpMessageHeaderAccessor accessor) {
    String userUid = resolveUserUid(accessor);
    String action = resolveAction(accessor, null);
    FWLogUtil.warn("WS业务异常(兜底) action=%s user=%s: %s", nullToDash(action),
        nullToDash(userUid), ex.getMessage());
    notifyUser(userUid, UserEventType.WS_ERROR, ex.getMessage(), action, accessor);
  }

  @MessageExceptionHandler(Exception.class)
  public void handleException(Exception ex, SimpMessageHeaderAccessor accessor) {
    String userUid = resolveUserUid(accessor);
    String action = resolveAction(accessor, null);
    FWLogUtil.error(
        String.format("WS系统异常(兜底) action=%s user=%s: %s", nullToDash(action),
            nullToDash(userUid), ex.getMessage()),
        ex);
    notifyUser(userUid, UserEventType.WS_ERROR, "操作失败，请稍后重试", action, accessor);
  }

  private void notifyUser(String userUid, UserEventType type, String message, String action,
      SimpMessageHeaderAccessor accessor) {
    if (userUid == null || userUid.isBlank()) {
      return;
    }
    try {
      Map<String, Object> payload = new HashMap<>();
      payload.put("eventType", type.name());
      payload.put("message", message);
      if (action != null) {
        payload.put("action", action);
      }
      SpaceScope scope = resolveScope(accessor);
      if (scope == null) {
        // 拿不到空间就不推：个人推送按空间过滤，无上下文时宁可漏推也不跨空间推
        FWLogUtil.warn("WS异常通知缺少空间上下文，跳过推送 user=%s", userUid);
        return;
      }
      SpaceContext.runWith(scope, () -> wsMessageSender.sendUserEvent(userUid, payload));
    } catch (Exception e) {
      FWLogUtil.warn("WS异常通知推送失败 user=%s", userUid, e);
    }
  }

  /**
   * 取本次 STOMP 消息所属会话的空间，由握手期写入的 session attributes 带出。
   * 异常兜底发生在业务方法之外，但仍在同一条入站消息的线程上，回放后即可按空间推送。
   */
  private static SpaceScope resolveScope(SimpMessageHeaderAccessor accessor) {
    if (accessor == null) {
      return null;
    }
    Map<String, Object> attributes = accessor.getSessionAttributes();
    if (attributes == null) {
      return null;
    }
    Object scope = attributes.get(JwtHandshakeInterceptor.SESSION_KEY_SPACE_SCOPE);
    return scope instanceof SpaceScope resolved ? resolved : null;
  }

  private static String resolveAction(SimpMessageHeaderAccessor accessor, String fallback) {
    if (fallback != null && !fallback.isBlank()) {
      return fallback;
    }
    String destination = accessor == null ? null : accessor.getDestination();
    if (destination == null || destination.isBlank()) {
      return null;
    }
    return destination.startsWith(SERVER_PREFIX)
        ? destination.substring(SERVER_PREFIX.length())
        : destination;
  }

  private static String resolveUserUid(SimpMessageHeaderAccessor accessor) {
    if (accessor == null) {
      return null;
    }
    Principal principal = accessor.getUser();
    if (principal != null && principal.getName() != null && !principal.getName().isBlank()) {
      return principal.getName();
    }
    return null;
  }

  private static String nullToDash(String value) {
    return value == null || value.isBlank() ? "-" : value;
  }
}
