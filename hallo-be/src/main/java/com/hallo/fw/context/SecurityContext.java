package com.hallo.fw.context;

import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import com.hallo.api.common.dto.User;
import com.hallo.api.common.enums.UserRoleType;
import com.hallo.fw.exception.BizException;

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

  /**
   * 要求当前登录人为全局管理员，否则抛错。后台管理类接口统一调它，
   * 与 {@link #isAdmin} 的宽松判断不同，这里是 fail-closed。
   */
  public static void requireAdmin() {
    if (!isAdmin()) {
      BizException.throwException("无权操作，仅管理员可访问");
    }
  }
}
