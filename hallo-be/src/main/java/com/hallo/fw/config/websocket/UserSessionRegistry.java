package com.hallo.fw.config.websocket;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Component;

/**
 * 用户活跃会话台账：自己记账 {@code uid → sessionId 集合}，不依赖 Spring 的
 * {@link org.springframework.messaging.simp.user.SimpUserRegistry} 判断「是否还有别的端在线」。
 * <p>
 * 不用注册表的理由：SockJS 的 xhr_streaming 传输在客户端消失后不会上报关闭——
 * 请求结束使 {@code AbstractHttpSockJsSession.isActive()} 变 false，心跳任务随即在第一个
 * 判断处直接返回，此后既不写帧也不关会话，该会话会永久滞留在注册表里。注册表只增不减、
 * 没有移除入口，一旦被污染就再也自愈不了，「首个 session」「最后一个 session」两个判定
 * 会永久失效（对端再也看不到该用户的上下线）。
 * <p>
 * 因此移除信号改由上层显式给出：STOMP DISCONNECT 帧、会话关闭事件。同一会话可能两条都来
 * （登出时客户端先发 DISCONNECT、随后关闭传输），故 {@link #removeSession} 必须幂等——
 * 只有「该会话确实在册、且移除后集合为空」才算作最后一个。这正是「找不到移除入口」的
 * 注册表做不到、而自己记账能做到的事。
 *
 * @author zhangxiaofeng
 */
@Component
public class UserSessionRegistry {

  private final Map<String, Set<String>> sessionsByUid = new ConcurrentHashMap<>();

  /**
   * 登记一个活跃会话
   *
   * @return 该用户此前没有任何活跃会话，即本次登记的是首个 session
   */
  public boolean addSession(String userUid, String sessionId) {
    if (userUid == null || sessionId == null) {
      return false;
    }
    boolean[] first = { false };
    sessionsByUid.compute(userUid, (uid, sessions) -> {
      Set<String> current = sessions == null ? ConcurrentHashMap.newKeySet() : sessions;
      // 必须看 add 的返回值：重复登记同一会话时集合大小不变，只看 size 会把它误判成首个
      first[0] = current.add(sessionId) && current.size() == 1;
      return current;
    });
    return first[0];
  }

  /**
   * 注销一个活跃会话。可重复调用：同一会话重复注销不会产生第二次「最后一个」。
   *
   * @return 该用户此后不再有任何活跃会话，即本次注销的是最后一个 session
   */
  public boolean removeSession(String userUid, String sessionId) {
    if (userUid == null || sessionId == null) {
      return false;
    }
    boolean[] last = { false };
    sessionsByUid.computeIfPresent(userUid, (uid, sessions) -> {
      if (!sessions.remove(sessionId)) {
        // 未登记过的会话（重复信号）：不动台账，也不该产生离线上报
        return sessions;
      }
      if (sessions.isEmpty()) {
        last[0] = true;
        return null;
      }
      return sessions;
    });
    return last[0];
  }

  /** 该用户当前活跃会话的 id 快照，仅用于日志与诊断 */
  public Set<String> getSessions(String userUid) {
    Set<String> sessions = userUid == null ? null : sessionsByUid.get(userUid);
    return sessions == null ? Set.of() : Set.copyOf(sessions);
  }
}
