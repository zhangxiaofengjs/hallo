package com.hallo.fw.config.interceptor;

import java.util.Map;

import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.http.server.ServletServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.server.HandshakeInterceptor;

import com.hallo.api.common.dto.User;
import com.hallo.fw.config.JwtUtil;
import com.hallo.fw.context.OnlineUserContext;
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

  private final OnlineUserContext loginUserContext;
  private final JwtUtil jwtUtil;

  @Override
  public boolean beforeHandshake(ServerHttpRequest request, ServerHttpResponse response,
      WebSocketHandler wsHandler, Map<String, Object> attributes) {
    if (request instanceof ServletServerHttpRequest servletRequest) {
      String token = servletRequest.getServletRequest().getParameter("token");
      if (token != null && !token.isEmpty()) {
        try {
          Claims claims = jwtUtil.parseToken(token);
          String uid = claims.getSubject();
          User user = loginUserContext.getUser(uid);
          if (user != null) {
            attributes.put(SESSION_KEY_USER, user);
            return true;
          }
        } catch (Exception e) {
          FWLogUtil.warn("WebSocket 握手 JWT 验证失败: {}", e.getMessage());
        }
      }
    }
    return false;
  }

  @Override
  public void afterHandshake(ServerHttpRequest request, ServerHttpResponse response,
      WebSocketHandler wsHandler, Exception exception) {
    // 无操作
  }
}
