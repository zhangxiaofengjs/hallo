package com.hallo.fw.config.interceptor;

import java.security.Principal;

import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.stereotype.Component;

import com.hallo.fw.config.websocket.UserPresenceTracker;
import com.hallo.fw.util.FWLogUtil;

import lombok.RequiredArgsConstructor;

/**
 * STOMP Channel 拦截器：捕获客户端主动发来的 DISCONNECT 帧，把该会话交给
 * {@link UserPresenceTracker} 摘除。
 * <p>
 * 必须在这一层做：DISCONNECT 帧 Spring 不发任何会话事件，SockJS xhr_streaming 传输层也不上报
 * 关闭，不拦就成僵尸会话、误判在线。帧上 sessionId / Principal 齐全，故须排在
 * {@link StompAuthChannelInterceptor} 之后注册；只依赖 fw 内判定组件、不碰 api 类型，
 * 避免绕回 broker 形成循环依赖。
 *
 * @author zhangxiaofeng
 */
@Component
@RequiredArgsConstructor
public class StompDisconnectInterceptor implements ChannelInterceptor {

  private final UserPresenceTracker presenceTracker;

  @Override
  public Message<?> preSend(Message<?> message, MessageChannel channel) {
    StompHeaderAccessor accessor = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
    if (accessor == null || StompCommand.DISCONNECT != accessor.getCommand()) {
      // 非断链的事件就不处理了
      return message;
    }

    Principal user = accessor.getUser();
    if (user == null) {
      FWLogUtil.warn("收到 STOMP DISCONNECT 但无法解析用户身份: sessionId=" + accessor.getSessionId());
      return message;
    }

    presenceTracker.sessionClosed(user.getName(), accessor.getSessionId());
    return message;
  }
}
