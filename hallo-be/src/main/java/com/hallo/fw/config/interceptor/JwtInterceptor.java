package com.hallo.fw.config.interceptor;

import java.util.Set;

import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import com.hallo.api.common.dto.User;
import com.hallo.api.components.space.SpaceCache;
import com.hallo.fw.config.JwtUtil;
import com.hallo.fw.context.SecurityContext;
import com.hallo.fw.context.SpaceContext;
import com.hallo.fw.context.SpaceScope;
import com.hallo.fw.context.UserCache;

import io.jsonwebtoken.Claims;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;

/**
 * 
 * @author zhangxiaofeng
 * @create 2025年10月11日 13:55:00
 */
@Component
@RequiredArgsConstructor
public class JwtInterceptor implements HandlerInterceptor {
  /**
   * 允许「无当前空间」访问的端点：只验身份，不绑定 SpaceContext。
   *
   * <p>
   * 创建首个空间的请求可能不带空间头（用户还没有任何空间），这类请求
   * 会在进入控制器之前就被 400 挡死，故放行。
   */
  private static final Set<String> SPACE_OPTIONAL_PATHS = Set.of(
      "/api/space/create");

  // 注入UserContext以使用其缓存功能
  private final UserCache userCache;
  private final SpaceCache spaceCache;
  private final JwtUtil jwtUtil;

  /**
   * 请求路径是否属于「无当前空间」端点。
   *
   * <p>
   * 必须先剥掉 context-path 再比对：应用 context-path 为 {@code /hallo}，容器交给
   * {@code getRequestURI()} 的是 {@code /hallo/api/space/create}，而本类拦截器的
   * {@code addPathPatterns("/api/**")} 走 Spring 的路径匹配，用的是不含前缀的路径。
   * 拿带前缀的 URI 直接查 {@link #SPACE_OPTIONAL_PATHS} 会永远查不中——白名单形同虚设。
   */
  private static boolean isSpaceOptionalPath(HttpServletRequest request) {
    String uri = request.getRequestURI();
    String contextPath = request.getContextPath();
    if (contextPath != null && !contextPath.isEmpty() && uri.startsWith(contextPath)) {
      uri = uri.substring(contextPath.length());
    }
    return SPACE_OPTIONAL_PATHS.contains(uri);
  }

  @Override
  public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
    String token = request.getHeader("Authorization");
    try {
      final String PREFIX = "Bearer ";
      if (token == null || !token.startsWith(PREFIX)) {
        response.setStatus(401);
        response.getWriter().write("{\"code\":401,\"message\":\"无效的Token\"}");
        return false;
      }

      Claims claims = jwtUtil.parseToken(token.substring(PREFIX.length()));

      String uid = claims.getSubject();
      User user = userCache.getUser(uid);

      if (user == null) {
        response.setStatus(401);
        response.getWriter().write("{\"code\":401,\"message\":\"无效的Token\"}");
        return false;
      }

      String spaceUid = request.getHeader(SpaceContext.HEADER_SPACE_UID);
      if (spaceUid == null) {
        if (isSpaceOptionalPath(request)) {
          // 身份已验，空间无关端点：不设 SpaceContext，下游若需要空间会自行 runWith
          request.setAttribute(SecurityContext.REQUEST_KEY_LOGIN_USER, user);
          return true;
        }
        response.setStatus(400);
        response.getWriter().write("{\"code\":400,\"message\":\"缺少 X-Space-Uid 请求头\"}");
        return false;
      }
      // 先解析空间再校验成员：空间不存在属于请求问题（400），
      // 空间存在但用户不在其中属于权限问题（body code 403）。顺序反了会让 400 永远发不出去。
      Long spaceId;
      try {
        spaceId = spaceCache.requireSpaceId(spaceUid);
      } catch (Exception e) {
        response.setStatus(400);
        response.getWriter().write("{\"code\":400,\"message\":\"空间不存在\"}");
        return false;
      }
      if (!spaceCache.hasMembership(user.getUid(), spaceUid)) {
        // 状态码与「身份无效」统一为 401：前端已不再回落到其它空间，收到 401 即登出，
        // 只留一条分支。body 的 code 仍标 403，它是前端区分本次 401 究竟是
        // 「被移出空间」还是「token 失效」的唯一依据，决定是否提示「你已被移出当前空间」。
        // 改状态码或 code 都要连前端 httpUtil 的 401 分支一起改。
        response.setStatus(401);
        response.getWriter().write("{\"code\":403,\"message\":\"不在指定空间，请重新登录\"}");
        return false;
      }

      // 保存到当前用户上下文
      request.setAttribute(SecurityContext.REQUEST_KEY_LOGIN_USER, user);
      SpaceContext.set(new SpaceScope(spaceId, spaceUid));
      return true;
    } catch (Exception e) {
      response.setStatus(401);
      response.getWriter().write("{\"code\":401,\"message\":\"无效的Token\"}");
      return false;
    }
  }

  @Override
  public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler, Exception ex) {
    SpaceContext.clear();
  }
}
