package com.hallo.fw.config.interceptor;

import java.security.Principal;

import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.MessageHandler;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ExecutorChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.stereotype.Component;

import com.hallo.api.common.dto.User;
import com.hallo.fw.context.SpaceContext;
import com.hallo.fw.context.SpaceScope;
import com.hallo.fw.util.FWLogUtil;

/**
 * STOMP Channel 拦截器：从 session attributes 取已认证用户补 Principal
 * （/user/{uid}/... 路由与 @MessageMapping 取身份都靠它），取空间进 SpaceContext。
 * <p>
 * SpaceContext 必须在 {@link #beforeHandle} 里设：preSend 与 handler 跑在不同线程，
 * preSend 里 set 的 ThreadLocal 对 handler 不可见。
 *
 * @author zhangxiaofeng
 * @create 2026年08月26日
 */
@Component
public class StompAuthChannelInterceptor implements ExecutorChannelInterceptor {

  @Override
  public Message<?> preSend(Message<?> message, MessageChannel channel) {
    StompHeaderAccessor accessor = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
    if (accessor != null && accessor.getSessionAttributes() != null) {
      User user = (User) accessor.getSessionAttributes()
          .get(JwtHandshakeInterceptor.SESSION_KEY_USER);
      if (user != null) {
        accessor.setUser(new Principal() {
          @Override
          public String getName() {
            return user.getUid();
          }
        });
      }
    }
    return message;
  }

  @Override
  public Message<?> beforeHandle(Message<?> message, MessageChannel channel, MessageHandler handler) {
    StompHeaderAccessor accessor = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
    Object rawScope = accessor == null || accessor.getSessionAttributes() == null ? null
        : accessor.getSessionAttributes().get(JwtHandshakeInterceptor.SESSION_KEY_SPACE_SCOPE);
    SpaceScope scope = rawScope instanceof SpaceScope resolved ? resolved : null;
    if (scope != null) {
      SpaceContext.set(scope);
    } else {
      FWLogUtil.warn("STOMP 消息缺少 SPACE_SCOPE: destination=%s", message.getHeaders().get("destination"));
      SpaceContext.clear();
    }
    return message;
  }

  @Override
  public void afterMessageHandled(Message<?> message, MessageChannel channel, MessageHandler handler,
      Exception ex) {
    SpaceContext.clear();
  }

  @Override
  public void afterSendCompletion(Message<?> message, MessageChannel channel, boolean received, Exception ex) {
    SpaceContext.clear();
  }
}
