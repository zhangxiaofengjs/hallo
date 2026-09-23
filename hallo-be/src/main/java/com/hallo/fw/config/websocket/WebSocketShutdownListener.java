package com.hallo.fw.config.websocket;

import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

import org.springframework.context.ApplicationListener;
import org.springframework.context.event.ContextClosedEvent;
import org.springframework.stereotype.Component;

import com.hallo.fw.util.FWLogUtil;

import lombok.RequiredArgsConstructor;

/**
 * 应用关闭（ContextClosedEvent，在 bean 销毁前触发，消息代理仍可用）时，
 * 主动通知所有已连接客户端（浏览器）立即断开：
 * <p>
 * 客户端按目的地 {@link PublicEndPoint#SYSTEM_SHUTDOWN} 识别停机（payload 为空）后
 * 主动断开 STOMP/SockJS 连接，避免 SockJS 的长轮询/流式请求在优雅停机期间一直挂在
 * "在途请求"里拖慢关闭速度（前端随之走"断开连接 → 点击重连"的正常断线处理，
 * 而非提示服务器重启）。
 *
 * @author zhangxiaofeng
 */
@Component
@RequiredArgsConstructor
public class WebSocketShutdownListener implements ApplicationListener<ContextClosedEvent> {

  private final WebSocketMessageTemplate webSocketMessageTemplate;

  private final AtomicBoolean executed = new AtomicBoolean(false);

  @Override
  public void onApplicationEvent(ContextClosedEvent event) {
    if (!executed.compareAndSet(false, true)) {
      return;
    }

    FWLogUtil.info("系统关闭：广播停机通知");
    webSocketMessageTemplate.sendPublic(PublicEndPoint.SYSTEM_SHUTDOWN, Map.of());
  }
}