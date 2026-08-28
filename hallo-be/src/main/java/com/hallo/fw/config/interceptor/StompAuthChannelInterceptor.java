package com.hallo.fw.config.interceptor;

import java.security.Principal;

import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.stereotype.Component;

import com.hallo.api.common.dto.User;

import lombok.extern.slf4j.Slf4j;

/**
 * STOMP Channel 拦截器：从 WebSocket session attributes 中取出已认证用户，
 * 设置为 STOMP Message 的 User，供 @MessageMapping 处理方法通过 Principal 获取。
 *
 * @author zhangxiaofeng
 * @create 2026年08月26日
 */
@Slf4j
@Component
public class StompAuthChannelInterceptor implements ChannelInterceptor {

  @Override
  public Message<?> preSend(Message<?> message, MessageChannel channel) {
    StompHeaderAccessor accessor = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
    if (accessor != null && StompCommand.SEND.equals(accessor.getCommand())) {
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
}
