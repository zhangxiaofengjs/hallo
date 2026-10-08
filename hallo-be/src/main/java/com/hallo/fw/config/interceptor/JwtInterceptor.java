package com.hallo.fw.config.interceptor;

import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import com.hallo.api.common.dto.User;
import com.hallo.api.common.enums.UserRoleType;
import com.hallo.api.components.space.SpaceCache;
import com.hallo.api.shared.mapper.model.SpaceRepositoryModel;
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
  // 注入UserContext以使用其缓存功能
  private final UserCache userCache;
  private final SpaceCache spaceCache;
  private final JwtUtil jwtUtil;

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
        response.setStatus(400);
        response.getWriter().write("{\"code\":400,\"message\":\"缺少 X-Space-Uid 请求头\"}");
        return false;
      }
      // 先解析空间再校验成员：空间不存在属于请求问题（400），
      // 空间存在但用户不在其中属于权限问题（body code 403）。顺序反了会让 400 永远发不出去。
      SpaceRepositoryModel space;
      try {
        space = spaceCache.requireSpace(spaceUid);
      } catch (Exception e) {
        response.setStatus(400);
        response.getWriter().write("{\"code\":400,\"message\":\"空间不存在\"}");
        return false;
      }
      Long spaceId = space.getId();
      // 先判锁定再判成员：锁定空间成员不可切入，全局 admin 放行（后台管理需要进出被锁空间）。
      if (!UserRoleType.ADMIN.equals(user.getRole())
          && Boolean.TRUE.equals(space.getLocked())) {
        response.setStatus(401);
        response.getWriter().write("{\"code\":403,\"message\":\"空间已锁定，请联系管理员\"}");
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
