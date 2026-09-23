package com.hallo.fw.config.websocket;

import java.util.Set;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

import com.hallo.api.common.enums.UserStatus;
import com.hallo.fw.util.FWLogUtil;

import lombok.RequiredArgsConstructor;

/**
 * 用户在线状态的判定中枢：把「某个会话开始/结束」翻译成「用户上线/离线」，判定依据是
 * {@link UserSessionRegistry} 里的自有台账。
 * <p>
 * 语义为「任一 session 存活即在线」：只有首个会话建立才广播上线，只有最后一个会话结束
 * 才广播离线。
 * <p>
 * 两个入口方法都是幂等的——同一会话重复上报不会产生第二次广播，因此可以让多个信号源
 * 都往这里送，不必先协调谁该负责。
 * <p>
 * 判定结果以 {@link UserStatusChangedEvent} 发布，chat 业务层订阅后广播给好友。本类因此
 * 不必依赖任何 chat 侧类型，整个「会话 → 在线状态」的推断都留在 fw 内闭环。
 *
 * @author zhangxiaofeng
 */
@Component
@RequiredArgsConstructor
public class UserPresenceTracker {

  private final UserSessionRegistry sessionRegistry;

  private final ApplicationEventPublisher eventPublisher;

  /**
   * 会话建立：仅在该用户的首个 session 建立时宣告上线
   */
  public void sessionOpened(String userUid, String sessionId) {
    boolean firstSession = sessionRegistry.addSession(userUid, sessionId);
    FWLogUtil.info("WebSocket 会话建立: userUid=" + userUid + ", sessionId=" + sessionId
        + ", 活跃会话=[" + describeSessions(userUid) + "], 首个session=" + firstSession);

    if (firstSession) {
      publishStatus(userUid, UserStatus.ONLINE);
    }
  }

  /**
   * 会话结束：仅在该用户的最后一个 session 结束时宣告离线
   */
  public void sessionClosed(String userUid, String sessionId) {
    boolean lastSession = sessionRegistry.removeSession(userUid, sessionId);
    FWLogUtil.info("WebSocket 会话结束: userUid=" + userUid + ", sessionId=" + sessionId
        + ", 活跃会话=[" + describeSessions(userUid) + "], 最后一个session=" + lastSession);

    if (lastSession) {
      publishStatus(userUid, UserStatus.OFFLINE);
    }
  }

  private void publishStatus(String userUid, UserStatus status) {
    eventPublisher.publishEvent(new UserStatusChangedEvent(userUid, status));
  }

  /**
   * 台账中该用户当前的 session id 列表，仅用于诊断：判定为「非首个 / 非最后一个」时，
   * 需要看清多出来的到底是真·多端连接，还是某条会话的结束信号没送到。
   */
  private String describeSessions(String userUid) {
    Set<String> sessions = sessionRegistry.getSessions(userUid);
    return sessions.isEmpty() ? "无" : String.join(",", sessions);
  }
}
