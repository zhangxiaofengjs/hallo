package com.hallo.fw.config.websocket;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.hallo.fw.config.interceptor.JwtHandshakeInterceptor;
import com.hallo.fw.context.SpaceScope;

class UserSessionRegistrySpaceTest {

  private static final SpaceScope SPACE_A = new SpaceScope(10L, "SA");
  private static final SpaceScope SPACE_B = new SpaceScope(20L, "SB");

  private UserSessionRegistry registry;

  @BeforeEach
  void setUp() {
    registry = new UserSessionRegistry();
  }

  @Test
  void sessionsOf_filtersBySpace() {
    registry.addSession("U1", "sess-a1", SPACE_A, null);
    registry.addSession("U1", "sess-a2", SPACE_A, null);
    registry.addSession("U1", "sess-b1", SPACE_B, null);

    assertEquals(Set.of("sess-a1", "sess-a2"), registry.sessionsOf("U1", 10L));
    assertEquals(Set.of("sess-b1"), registry.sessionsOf("U1", 20L));
  }

  @Test
  void sessionsOf_emptyForUnknownSpaceOrUser() {
    registry.addSession("U1", "sess-a1", SPACE_A, null);

    assertTrue(registry.sessionsOf("U1", 999L).isEmpty());
    assertTrue(registry.sessionsOf("U2", 10L).isEmpty());
    assertTrue(registry.sessionsOf(null, 10L).isEmpty());
  }

  @Test
  void addSession_reportsFirstPerSpaceNotPerUser() {
    assertTrue(registry.addSession("U1", "sess-a1", SPACE_A, null));
    assertFalse(registry.addSession("U1", "sess-a2", SPACE_A, null));
    // 同一用户换到另一个空间，对那个空间而言仍是首个会话
    assertTrue(registry.addSession("U1", "sess-b1", SPACE_B, null));
  }

  @Test
  void addSession_rejectsMissingScope() {
    assertFalse(registry.addSession("U1", "sess-a1", null, null));
    assertFalse(registry.addSession(null, "sess-a1", SPACE_A, null));
    assertFalse(registry.addSession("U1", null, SPACE_A, null));
    assertTrue(registry.sessionsOf("U1", 10L).isEmpty());
  }

  @Test
  void addSession_duplicateNotCountedAsFirst() {
    assertTrue(registry.addSession("U1", "sess-a1", SPACE_A, null));
    assertFalse(registry.addSession("U1", "sess-a1", SPACE_A, null));
  }

  @Test
  void removeSession_reportsLastPerSpace() {
    registry.addSession("U1", "sess-a1", SPACE_A, null);
    registry.addSession("U1", "sess-a2", SPACE_A, null);
    registry.addSession("U1", "sess-b1", SPACE_B, null);

    // 空间 A 还剩一个端，不算该空间最后一个
    assertFalse(registry.removeSession("U1", "sess-a1"));
    assertTrue(registry.removeSession("U1", "sess-a2"));
    // 空间 B 独立判定：摘掉它就是 B 的最后一个，与 A 已空无关
    assertTrue(registry.removeSession("U1", "sess-b1"));
  }

  @Test
  void removeSession_oneSpaceEmptiesWhileOtherStillOnline() {
    registry.addSession("U1", "sess-a1", SPACE_A, null);
    registry.addSession("U1", "sess-b1", SPACE_B, null);

    // A 空了但 B 还有端：只就 A 报一次下线，B 的台账不受牵连
    assertTrue(registry.removeSession("U1", "sess-a1"));
    assertTrue(registry.sessionsOf("U1", 10L).isEmpty());
    assertEquals(Set.of("sess-b1"), registry.sessionsOf("U1", 20L));

    // 随后 B 也空，单独就 B 再报一次
    assertTrue(registry.removeSession("U1", "sess-b1"));
  }

  @Test
  void removeSession_isIdempotent() {
    registry.addSession("U1", "sess-a1", SPACE_A, null);

    assertTrue(registry.removeSession("U1", "sess-a1"));
    assertFalse(registry.removeSession("U1", "sess-a1"));
  }

  @Test
  void removeSession_ignoresUnknownSession() {
    registry.addSession("U1", "sess-a1", SPACE_A, null);

    assertFalse(registry.removeSession("U1", "never-registered"));
    assertEquals(Set.of("sess-a1"), registry.sessionsOf("U1", 10L));
  }

  @Test
  void scopeOfSession_returnsScopeThenNullAfterRemoval() {
    registry.addSession("U1", "sess-a1", SPACE_A, null);

    assertEquals(SPACE_A, registry.scopeOfSession("sess-a1"));
    assertNull(registry.scopeOfSession("unknown"));

    registry.removeSession("U1", "sess-a1");
    assertNull(registry.scopeOfSession("sess-a1"));
  }

  @Test
  void getSessions_stillReportsAllSessionsAcrossSpaces() {
    registry.addSession("U1", "sess-a1", SPACE_A, null);
    registry.addSession("U1", "sess-b1", SPACE_B, null);

    assertEquals(Set.of("sess-a1", "sess-b1"), registry.getSessions("U1"));
  }

  @Test
  void moveSession_updatesScopeAndReportsBoundaries() {
    registry.addSession("U1", "sess-a1", SPACE_A, null);
    registry.addSession("U1", "sess-b1", SPACE_B, null);

    UserSessionRegistry.MoveResult result = registry.moveSession("U1", "sess-a1", SPACE_B);

    assertEquals(SPACE_A, result.oldScope());
    // sess-a1 是 A 里唯一的端，搬走即 A 变空
    assertTrue(result.lastInOldSpace());
    // B 里已有 sess-b1，搬入不算首个
    assertFalse(result.firstInNewSpace());
    assertEquals(SPACE_B, registry.scopeOfSession("sess-a1"));
    assertTrue(registry.sessionsOf("U1", 10L).isEmpty());
    assertEquals(Set.of("sess-a1", "sess-b1"), registry.sessionsOf("U1", 20L));
  }

  @Test
  void moveSession_reportsFirstInNewSpaceWhenEmpty() {
    registry.addSession("U1", "sess-a1", SPACE_A, null);

    UserSessionRegistry.MoveResult result = registry.moveSession("U1", "sess-a1", SPACE_B);

    assertTrue(result.lastInOldSpace());
    assertTrue(result.firstInNewSpace());
  }

  @Test
  void moveSession_sameSpaceIsNoOp() {
    registry.addSession("U1", "sess-a1", SPACE_A, null);

    UserSessionRegistry.MoveResult result = registry.moveSession("U1", "sess-a1", SPACE_A);

    assertEquals(SPACE_A, result.oldScope());
    assertFalse(result.lastInOldSpace());
    assertFalse(result.firstInNewSpace());
  }

  @Test
  void clientSessionId_indexedOnAddAndClearedOnRemove() {
    Map<String, Object> attributes = new HashMap<>();
    attributes.put(JwtHandshakeInterceptor.SESSION_KEY_CLIENT_SESSION_ID, "client-1");
    registry.addSession("U1", "sess-a1", SPACE_A, attributes);

    UserSessionRegistry.ClientSession located = registry.sessionOfClient("client-1");
    assertEquals("sess-a1", located.sessionId());
    assertEquals(attributes, located.attributes());

    registry.removeSession("U1", "sess-a1");
    assertNull(registry.sessionOfClient("client-1"));
  }

  @Test
  void clientSessionId_absentWhenAttributesMissing() {
    registry.addSession("U1", "sess-a1", SPACE_A, null);

    assertNull(registry.sessionOfClient("client-1"));
  }
}
