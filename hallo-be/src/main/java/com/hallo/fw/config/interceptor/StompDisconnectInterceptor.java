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
 * 为什么必须在这一层做：客户端 DISCONNECT 时 Spring 不发布任何会话事件。
 * {@code StompSubProtocolHandler} 只为 CONNECT / SUBSCRIBE / UNSUBSCRIBE 发事件，
 * DISCONNECT 帧只是被转发到 clientInboundChannel 就结束了，既不发事件也不关会话——
 * 于是「登出」这条最该被感知的路径反而完全没有信号。传输层也不兜底：SockJS 的
 * xhr_streaming 传输在连接消失后同样不报关闭，会话就此变成僵尸，对端会一直看到该用户在线。
 * <p>
 * 实测过帧上该有的信息都在：{@code StompSubProtocolHandler.handleMessageFromClient} 在把
 * 消息投进 clientInboundChannel 之前，无条件设置了 sessionId、session attributes 和
 * Principal。Principal 由 {@link StompAuthChannelInterceptor} 依据 session attributes 写入，
 * 因此本拦截器必须排在它之后注册（见 {@code WebSocketConfig#configureClientInboundChannel}）。
 * <p>
 * 直接依赖 {@link UserPresenceTracker} 是本类的一个自觉约束：本类由 {@code WebSocketConfig}
 * 注入，而 broker 基础设施（{@code DelegatingWebSocketMessageBrokerConfiguration}）又依赖
 * {@code WebSocketConfig}，所以本类所处的 Bean 创建路径位于 broker 内部。这条路径上每多一个
 * 依赖，就多一次绕回 broker 的机会——开发期间真的踩到过一次：当时判定组件还依赖 ChatService，
 * 而 ChatService → WsMessageSender → SimpMessagingTemplate 绕回 broker，应用直接报 cycle
 * 起不来。判定组件搬到 fw 并摘掉 ChatService 之后这条链已经不存在，但依赖图一旦变化仍要先
 * 确认起得来——cycle 会以完整调用链的形式炸在启动日志里，看得见，别指望它静默。
 * <p>
 * 同理，本类不得 import 任何 api 类型（fw 不能调用 api）：它只说「这个会话结束了」，
 * 至于结束意味着什么，由 fw 侧的 {@link UserPresenceTracker} 判定。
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
      return message;
    }

    Principal user = accessor.getUser();
    if (user == null) {
      // 与其它路径对称地留痕：没有这行就无法区分「DISCONNECT 帧压根没发过来」与
      // 「发过来了但解析不出身份」
      FWLogUtil.info("收到 STOMP DISCONNECT 但无法解析用户身份: sessionId=" + accessor.getSessionId());
      return message;
    }

    presenceTracker.sessionClosed(user.getName(), accessor.getSessionId());
    return message;
  }
}
