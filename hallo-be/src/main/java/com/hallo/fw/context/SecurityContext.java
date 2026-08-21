package com.hallo.fw.context;

import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import com.hallo.api.common.dto.User;
import com.hallo.api.common.enums.UserRoleType;

import jakarta.servlet.http.HttpServletRequest;

/**
 * 登录用户上下文管理
 * 
 * @author zhangxiaofeng
 * @create 2025年9月28日 18:57:59
 */
@Component
public class SecurityContext {
  public static final String REQUEST_KEY_LOGIN_USER = "__HALLO_REQUEST_KEY_LOGIN_USER__";

  public static Long getUserId() {
    return getUser().getId();
  }

  public static String getUserUid() {
    return getUser().getUid();
  }

  public static User getUser() {
    ServletRequestAttributes attributes = (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
    if (attributes != null) {
      HttpServletRequest request = attributes.getRequest();
      return (User) request.getAttribute(SecurityContext.REQUEST_KEY_LOGIN_USER);
    }
    return null;
  }

  public static boolean isAdmin() {
    User u = getUser();
    if (u != null) {
      return UserRoleType.ADMIN.equals(u.getRole());
    }
    return false;
  }
}
