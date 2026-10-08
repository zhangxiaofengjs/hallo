package com.hallo.fw.config.websocket;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Component;

import com.hallo.fw.config.interceptor.JwtHandshakeInterceptor;
import com.hallo.fw.context.SpaceScope;

/**
 * 用户活跃会话台账：{@code uid → sessionId 集合}，另记 {@code sessionId → SpaceScope} 做空间隔离。
 * 一个用户支持多个标签打开（多个Session）
 * <p>
 * 不用 SimpUserRegistry：SockJS xhr_streaming 断连不上报关闭，僵尸会话永久滞留、无移除入口，
 * 「首个 / 最后一个」判定永久失效。故移除只认上层显式的 DISCONNECT 帧和会话关闭事件，
 * {@link #removeSession} 必须幂等；上下线按 {@code (uid, space)} 粒度判定。
 *
 * @author zhangxiaofeng
 */
@Component
public class UserSessionRegistry {

  /**
   * 单个活跃会话的台账条目：归属用户、绑定空间、attributes 活引用、客户端会话 id 收拢在一条记录上。
   * <p>
   * attributes 存的是 {@code WebSocketSession.getAttributes()} 同一实例（活引用）：HTTP 侧切空间
   * （{@code /login/switch-space}）改写它即改写会话属性，不重建会话。
   */
  private record SessionEntry(String userUid, SpaceScope scope, Map<String, Object> attributes,
      String clientSessionId) {
  }

  /** 会话主表：STOMP 会话 session-id → 台账条目 */
  private final Map<String, SessionEntry> sessionsById = new ConcurrentHashMap<>();

  /** 用户索引：用户 uid → 该用户全部活跃会话 id（跨空间，仅用于诊断；按空间判定走条目里的 scope 过滤） */
  private final Map<String, Set<String>> sessionIdsByUid = new ConcurrentHashMap<>();

  /**
   * 登记一个活跃会话，并绑定其所属空间
   *
   * @return 该用户在<b>该空间</b>下此前没有任何活跃会话，即本次登记的是这个空间的首个 session
   */
  public boolean addSession(String userUid, String sessionId, SpaceScope scope,
      Map<String, Object> sessionAttributes) {
    if (userUid == null || sessionId == null || scope == null) {
      return false;
    }
    String clientSessionId = null;
    if (sessionAttributes != null) {
      Object raw = sessionAttributes.get(JwtHandshakeInterceptor.SESSION_KEY_CLIENT_SESSION_ID);
      if (raw instanceof String csi) {
        clientSessionId = csi;
      }
    }
    sessionsById.put(sessionId, new SessionEntry(userUid, scope, sessionAttributes, clientSessionId));
    boolean[] first = { false };
    sessionIdsByUid.compute(userUid, (uid, sessions) -> {
      Set<String> current = sessions == null ? ConcurrentHashMap.newKeySet() : sessions;
      // 避免重复登记，看当前session是否已处理，如果未处理则看指定空间是否第一次上线
      if (current.add(sessionId) && countInSpace(current, scope.spaceId()) == 1) {
        first[0] = true;
      }
      return current;
    });
    return first[0];
  }

  /**
   * 注销一个活跃会话。可重复调用：同一会话重复注销不会产生第二次「最后一个」。
   *
   * @return 该用户在<b>该会话所属空间</b>下此后不再有任何活跃会话，即本次注销的是这个空间的
   *         最后一个 session
   */
  public boolean removeSession(String userUid, String sessionId) {
    if (userUid == null || sessionId == null) {
      return false;
    }
    // 必须在摘除前取条目：摘除后 scope 就拿不到了
    SessionEntry entry = sessionsById.get(sessionId);
    SpaceScope scope = entry == null ? null : entry.scope();
    boolean[] last = { false };
    sessionIdsByUid.computeIfPresent(userUid, (uid, sessions) -> {
      if (!sessions.remove(sessionId)) {
        // 未登记过的会话（重复信号）：不动台账，也不该产生离线上报
        return sessions;
      }
      if (scope != null && countInSpace(sessions, scope.spaceId()) == 0) {
        last[0] = true;
      }
      if (sessions.isEmpty()) {
        return null;
      }
      return sessions;
    });
    sessionsById.remove(sessionId);
    return last[0];
  }

  /**
   * 按客户端会话 id 定位到的 WS 会话：STOMP 会话 id + attributes 活引用。
   * 切空间翻转会话时两样都要（改 attributes、调 sessionMoved），一次查出，不分两步。
   */
  public record ClientSession(String sessionId, Map<String, Object> attributes) {
  }

  /**
   * 按客户端会话 id 定位 WS 会话；未登记的返回 null。
   * 客户端生成的 id 握手时写进 session attributes，HTTP 侧切空间凭它定位要翻的会话
   * （STOMP 会话 id 客户端无从得知）。切空间是低频用户操作，直接扫主表即可，不另建索引。
   */
  public ClientSession sessionOfClient(String clientSessionId) {
    if (clientSessionId == null) {
      return null;
    }
    for (var e : sessionsById.entrySet()) {
      if (clientSessionId.equals(e.getValue().clientSessionId())) {
        return new ClientSession(e.getKey(), e.getValue().attributes());
      }
    }
    return null;
  }

  /**
   * 该用户在指定空间下的活跃会话 id 快照。个人推送按它过滤：只发同一空间里的那些端，
   * 避免同一账号在另一个空间的端收到本空间的消息
   */
  public Set<String> sessionsOf(String userUid, Long spaceId) {
    Set<String> sessionIds = userUid == null ? null : sessionIdsByUid.get(userUid);
    if (sessionIds == null || sessionIds.isEmpty()) {
      return Set.of();
    }
    Set<String> matched = new HashSet<>();
    for (String sessionId : sessionIds) {
      SessionEntry entry = sessionsById.get(sessionId);
      if (entry != null && entry.scope() != null && entry.scope().spaceId().equals(spaceId)) {
        matched.add(sessionId);
      }
    }
    return matched;
  }

  /** 该会话绑定的空间；未登记过的会话返回 null */
  public SpaceScope scopeOfSession(String sessionId) {
    SessionEntry entry = sessionId == null ? null : sessionsById.get(sessionId);
    return entry == null ? null : entry.scope();
  }

  /**
   * 该用户是否有绑定在指定空间<b>之外</b>的活跃会话（跨空间未读通知的内存预筛：
   * 没有这样的会话时事件没有接收端，可跳过计数查询）。
   */
  public boolean hasSessionOutsideSpace(String userUid, Long spaceId) {
    Set<String> sessionIds = userUid == null ? null : sessionIdsByUid.get(userUid);
    if (sessionIds == null || sessionIds.isEmpty()) {
      return false;
    }
    for (String sessionId : sessionIds) {
      SessionEntry entry = sessionsById.get(sessionId);
      if (entry != null && entry.scope() != null && !spaceId.equals(entry.scope().spaceId())) {
        return true;
      }
    }
    return false;
  }

  /** 切空间的结果：旧空间是否因此变空、新空间是否因此从无到有 */
  public record MoveResult(SpaceScope oldScope, boolean lastInOldSpace, boolean firstInNewSpace) {
  }

  /**
   * 把一个已登记（或迟到未登记）的会话搬到新空间，并同步更新台账。
   * <p>
   * 切空间只翻 sessionAttributes，不重建会话：若不同步这里，
   * {@link #sessionsOf} 会继续用旧空间过滤，导致新空间的推送全部落空。
   */
  public MoveResult moveSession(String userUid, String sessionId, SpaceScope newScope) {
    if (userUid == null || sessionId == null || newScope == null) {
      return null;
    }
    SessionEntry entry = sessionsById.get(sessionId);
    SpaceScope oldScope = entry == null ? null : entry.scope();
    if (oldScope != null && oldScope.spaceId().equals(newScope.spaceId())) {
      return new MoveResult(oldScope, false, false);
    }
    // 迟到未登记的会话顺手补条目（attributes 为空，等 CONNECT 到后再由 addSession 补齐）；
    // 已登记的只翻空间，活引用与客户端会话 id 原样保留
    sessionsById.compute(sessionId, (id, existing) -> existing == null
        ? new SessionEntry(userUid, newScope, null, null)
        : new SessionEntry(existing.userUid(), newScope, existing.attributes(),
            existing.clientSessionId()));
    sessionIdsByUid.compute(userUid, (uid, sessions) -> {
      Set<String> current = sessions == null ? ConcurrentHashMap.newKeySet() : sessions;
      current.add(sessionId);
      return current;
    });
    Set<String> sessions = sessionIdsByUid.getOrDefault(userUid, Set.of());
    boolean lastInOld = oldScope != null && countInSpace(sessions, oldScope.spaceId()) == 0;
    boolean firstInNew = countInSpace(sessions, newScope.spaceId()) == 1;
    return new MoveResult(oldScope, lastInOld, firstInNew);
  }

  /** 该用户当前活跃会话的 id 快照（跨空间），仅用于日志与诊断 */
  public Set<String> getSessions(String userUid) {
    Set<String> sessionIds = userUid == null ? null : sessionIdsByUid.get(userUid);
    return sessionIds == null ? Set.of() : Set.copyOf(sessionIds);
  }

  /** 数一下这批会话里落在指定空间的有几个：==1 是首个，==0 是最后一个，上下线就看它 */
  private int countInSpace(Set<String> sessionIds, Long spaceId) {
    int count = 0;
    for (String sessionId : sessionIds) {
      SessionEntry entry = sessionsById.get(sessionId);
      if (entry != null && entry.scope() != null && entry.scope().spaceId().equals(spaceId)) {
        count++;
      }
    }
    return count;
  }
}
