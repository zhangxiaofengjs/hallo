package com.hallo.fw.config.interceptor;

import java.io.IOException;

import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import com.hallo.api.common.dto.User;
import com.hallo.fw.config.JwtUtil;
import com.hallo.fw.context.SecurityContext;
import com.hallo.fw.context.UserCache;

import io.jsonwebtoken.Claims;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;

/**
 * 文件下载鉴权：{@code /file/**} 的请求来自 {@code <img>}/{@code <video>}/{@code <a>}，
 * 浏览器发不出 Authorization 头，改验登录态 cookie（cookie 里是同一个 JWT，无状态保持）。
 *
 * <p>
 * cookie 不随 URL 转移：链接被复制给他人时 cookie 不跟着走，从根上防「转发链接给圈外人」；
 * 已登录的外人则由下载控制器的空间成员校验挡下（403）。
 */
@Component
@RequiredArgsConstructor
public class FileAuthInterceptor implements HandlerInterceptor {
  private final UserCache userCache;
  private final JwtUtil jwtUtil;

  @Override
  public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
    String token = cookieValue(request, JwtUtil.TOKEN_COOKIE_NAME);
    try {
      if (token == null || token.isEmpty()) {
        return unauthorized(response);
      }
      Claims claims = jwtUtil.parseToken(token);
      User user = userCache.getUser(claims.getSubject());
      if (user == null) {
        return unauthorized(response);
      }
      request.setAttribute(SecurityContext.REQUEST_KEY_LOGIN_USER, user);
      return true;
    } catch (Exception e) {
      return unauthorized(response);
    }
  }

  private static String cookieValue(HttpServletRequest request, String name) {
    Cookie[] cookies = request.getCookies();
    if (cookies == null) {
      return null;
    }
    for (Cookie cookie : cookies) {
      if (name.equals(cookie.getName())) {
        return cookie.getValue();
      }
    }
    return null;
  }

  private static boolean unauthorized(HttpServletResponse response) throws IOException {
    response.setStatus(401);
    response.getWriter().write("{\"code\":401,\"message\":\"无效的Token\"}");
    return false;
  }
}
