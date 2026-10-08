package com.hallo.fw.config.interceptor;

import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.http.server.ServletServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.server.HandshakeInterceptor;

import com.hallo.api.common.dto.User;
import com.hallo.api.common.enums.UserRoleType;
import com.hallo.api.components.space.SpaceCache;
import com.hallo.api.shared.mapper.model.SpaceRepositoryModel;
import com.hallo.fw.config.JwtUtil;
import com.hallo.fw.context.SpaceContext;
import com.hallo.fw.context.SpaceScope;
import com.hallo.fw.context.UserCache;
import com.hallo.fw.util.FWLogUtil;

import io.jsonwebtoken.Claims;
import lombok.RequiredArgsConstructor;

/**
 * WebSocket 握手拦截器：从 SockJS 查询参数提取 JWT 并验证，将用户信息存入 session attributes。
 * 后续 STOMP ChannelInterceptor 可从 session attributes 中获取已认证用户。
 *
 * @author zhangxiaofeng
 * @create 2026年08月26日
 */
@Component
@RequiredArgsConstructor
public class JwtHandshakeInterceptor implements HandshakeInterceptor {

  public static final String SESSION_KEY_USER = "AUTHENTICATED_USER";
  public static final String SESSION_KEY_SPACE_SCOPE = "SPACE_SCOPE";

  /**
   * 客户端自生成的会话 id：同一账号可开多个 WS 会话，HTTP 侧切空间要指明翻哪一个，
   * 而 STOMP 会话 id 客户端无从得知，故由客户端生成、握手时带入
   */
  public static final String SESSION_KEY_CLIENT_SESSION_ID = "CLIENT_SESSION_ID";

  private final UserCache userCache;
  private final SpaceCache spaceCache;
  private final JwtUtil jwtUtil;

  @Override
  public boolean beforeHandshake(ServerHttpRequest request, ServerHttpResponse response,
      WebSocketHandler wsHandler, Map<String, Object> attributes) {
    if (!(request instanceof ServletServerHttpRequest servletRequest)) {
      response.setStatusCode(HttpStatus.UNAUTHORIZED);
      return false;
    }
    String token = servletRequest.getServletRequest().getParameter("token");
    if (token == null || token.isEmpty()) {
      response.setStatusCode(HttpStatus.UNAUTHORIZED);
      return false;
    }
    User user;
    try {
      Claims claims = jwtUtil.parseToken(token);
      user = userCache.getUser(claims.getSubject());
    } catch (Exception e) {
      FWLogUtil.warn("WebSocket 握手 JWT 验证失败: {}", e.getMessage());
      response.setStatusCode(HttpStatus.UNAUTHORIZED);
      return false;
    }
    if (user == null) {
      response.setStatusCode(HttpStatus.UNAUTHORIZED);
      return false;
    }

    // 与 HTTP 侧同一套语义：400 = 请求本身有问题，401 = 身份无效或空间无权。

    // 原生 WebSocket 不支持自定义 header，spaceUid 走查询参数；header 作为 XHR 回退传输的备选
    String spaceUid = servletRequest.getServletRequest().getParameter("spaceUid");
    if (spaceUid == null || spaceUid.isEmpty()) {
      spaceUid = servletRequest.getServletRequest().getHeader(SpaceContext.HEADER_SPACE_UID);
    }
    if (spaceUid == null) {
      FWLogUtil.warn("WebSocket 握手缺少 X-Space-Uid: uid=%s", user.getUid());
      response.setStatusCode(HttpStatus.BAD_REQUEST);
      return false;
    }
    SpaceRepositoryModel space;
    try {
      space = spaceCache.requireSpace(spaceUid);
    } catch (Exception e) {
      FWLogUtil.warn("WebSocket 握手空间不存在: uid=%s, space=%s", user.getUid(), spaceUid);
      response.setStatusCode(HttpStatus.BAD_REQUEST);
      return false;
    }
    Long spaceId = space.getId();
    if (!UserRoleType.ADMIN.equals(user.getRole())
        && Boolean.TRUE.equals(space.getLocked())) {
      FWLogUtil.warn("WebSocket 握手空间已锁定: uid=%s, space=%s", user.getUid(), spaceUid);
      response.setStatusCode(HttpStatus.UNAUTHORIZED);
      return false;
    }
    if (!spaceCache.hasMembership(user.getUid(), spaceUid)) {
      FWLogUtil.warn("WebSocket 握手非空间成员: uid=%s, space=%s", user.getUid(), spaceUid);
      response.setStatusCode(HttpStatus.UNAUTHORIZED);
      return false;
    }

    attributes.put(SESSION_KEY_USER, user);
    attributes.put(SESSION_KEY_SPACE_SCOPE, new SpaceScope(spaceId, spaceUid));
    String clientSessionId = servletRequest.getServletRequest().getParameter("clientSessionId");
    if (clientSessionId != null && !clientSessionId.isEmpty()) {
      attributes.put(SESSION_KEY_CLIENT_SESSION_ID, clientSessionId);
    }
    return true;
  }

  @Override
  public void afterHandshake(ServerHttpRequest request, ServerHttpResponse response,
      WebSocketHandler wsHandler, Exception exception) {
    // 无操作
  }
}
