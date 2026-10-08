package com.hallo.fw.config.websocket;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Configuration;
import org.springframework.messaging.simp.config.ChannelRegistration;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;

import com.hallo.fw.config.interceptor.JwtHandshakeInterceptor;
import com.hallo.fw.config.interceptor.StompAuthChannelInterceptor;
import com.hallo.fw.config.interceptor.StompDisconnectInterceptor;

/**
 * WebSocket/STOMP 总装配：端点、消息代理与 inbound 拦截器链。
 * <p>
 * 端点 {@code /ws}（SockJS 回退）握手时由 {@link JwtHandshakeInterceptor} 验 JWT 并绑定用户与空间；
 * clientInboundChannel 上 {@link StompAuthChannelInterceptor} 先补 Principal 再由
 * {@link StompDisconnectInterceptor} 处理 DISCONNECT 帧，顺序不可换；代理前缀 {@code /server}
 * 进 {@code @MessageMapping}，{@code /topic} 与 {@code /user} 走简单代理并按 15s 心跳保活。
 *
 * @author zhangxiaofeng
 */
@Configuration
@EnableWebSocketMessageBroker
public class WebSocketConfig implements WebSocketMessageBrokerConfigurer {

  private static final long HEARTBEAT_INTERVAL_MS = 15000L;

  private final JwtHandshakeInterceptor jwtHandshakeInterceptor;
  private final StompAuthChannelInterceptor stompAuthChannelInterceptor;
  private final StompDisconnectInterceptor stompDisconnectInterceptor;
  private final TaskScheduler webSocketHeartbeatTaskScheduler;

  public WebSocketConfig(
      JwtHandshakeInterceptor jwtHandshakeInterceptor,
      StompAuthChannelInterceptor stompAuthChannelInterceptor,
      StompDisconnectInterceptor stompDisconnectInterceptor,
      @Qualifier("webSocketHeartbeatTaskScheduler") TaskScheduler webSocketHeartbeatTaskScheduler) {
    this.jwtHandshakeInterceptor = jwtHandshakeInterceptor;
    this.stompAuthChannelInterceptor = stompAuthChannelInterceptor;
    this.stompDisconnectInterceptor = stompDisconnectInterceptor;
    this.webSocketHeartbeatTaskScheduler = webSocketHeartbeatTaskScheduler;
  }

  /**
   * 注册 STOMP 端点：{@code /ws} 全源允许跨域，握手期验 JWT 并写入用户与空间，
   * 开 SockJS 回退以兼容不支持原生 WebSocket 的网络环境。
   */
  @Override
  public void registerStompEndpoints(StompEndpointRegistry registry) {
    // 注册 STOMP 端点，客户端将使用这个端点连接到 WebSocket 服务器
    registry.addEndpoint("/ws")
        // .setAllowedOrigins("*") // 允许所有来源的跨域请求
        .setAllowedOriginPatterns("*")
        .addInterceptors(jwtHandshakeInterceptor)
        .withSockJS(); // 启用 SockJS 回退选项
  }

  /**
   * 配置消息代理：{@code /server} 前缀进应用（{@code @MessageMapping}），
   * {@code /topic} 与 {@code /user} 走内存简单代理，心跳 15s 双向保活，
   * 用户目的地前缀 {@code /user} 供点对点推送按 uid 路由。
   */
  @Override
  public void configureMessageBroker(MessageBrokerRegistry registry) {
    // 客户端→服务器：客户端消息以 /server/send-message 开头的地址将被转发到
    // @MessageMapping("/send-message")
    registry.setApplicationDestinationPrefixes("/server");

    // 服务器→客户端：
    // 消息以 /topic 开头的地址将被转发到 @SendTo("/topic/{destination}")
    // 消息以 /user 开头的地址将被转发到 @SendToUser("/user/{destination}")
    registry.enableSimpleBroker("/topic", "/user")
        .setTaskScheduler(webSocketHeartbeatTaskScheduler)
        .setHeartbeatValue(new long[] { HEARTBEAT_INTERVAL_MS, HEARTBEAT_INTERVAL_MS });

    // 服务器通过 @SendToUser("/xxx") 发送消息 → 实际目的地为 /user/{userId}/xxx ，其中
    // {userId} 是动态替换的用户标识。
    registry.setUserDestinationPrefix("/user");
  }

  /**
   * 装配 clientInboundChannel 拦截器链：先认证补 Principal，再捕获 DISCONNECT。
   * 后者禁业务依赖，否则经 broker 基础设施绕回形成循环依赖导致启动失败。
   */
  @Override
  public void configureClientInboundChannel(ChannelRegistration registration) {
    // 顺序有意义：StompAuthChannelInterceptor 先按 session attributes 为消息补上 Principal，
    // StompDisconnectInterceptor 依赖它来解析 DISCONNECT 帧的归属用户。
    //
    // 注意 StompDisconnectInterceptor 必须保持「无业务依赖」：本配置类收集的拦截器会被
    // broker 基础设施依赖，若某个拦截器反向依赖了 ChatService（→ WsMessageSender →
    // SimpMessagingTemplate），就会与 DelegatingWebSocketMessageBrokerConfiguration
    // 构成循环依赖，应用直接起不来。它因此只发布事件，由 WebSocketSessionListener 消费。
    registration.interceptors(stompAuthChannelInterceptor, stompDisconnectInterceptor);
  }
}
