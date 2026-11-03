package com.hallo.fw.config.websocket;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.messaging.simp.SimpMessagingTemplate;

import com.hallo.fw.context.SpaceContext;
import com.hallo.fw.context.SpaceScope;

class WebSocketMessageTemplateSpaceTest {

  private static final SpaceScope SPACE_A = new SpaceScope(10L, "SA");
  private static final SpaceScope SPACE_B = new SpaceScope(20L, "SB");

  private SimpMessagingTemplate messagingTemplate;
  private UserSessionRegistry sessionRegistry;
  private WebSocketMessageTemplate template;

  @BeforeEach
  void setUp() {
    messagingTemplate = mock(SimpMessagingTemplate.class);
    sessionRegistry = new UserSessionRegistry();
    template = new WebSocketMessageTemplate(messagingTemplate, sessionRegistry);
  }

  @AfterEach
  void tearDown() {
    SpaceContext.clear();
  }

  @Test
  void sendUser_reachesOnlySessionsInCurrentSpace() {
    sessionRegistry.addSession("U1", "sess-a1", SPACE_A, null);
    sessionRegistry.addSession("U1", "sess-b1", SPACE_B, null);
    SpaceContext.set(SPACE_A);

    template.sendUser(UserEndPoint.MESSAGE, SpaceTarget.CURRENT, "U1", "payload");

    ArgumentCaptor<Map<String, Object>> headers = ArgumentCaptor.forClass(Map.class);
    verify(messagingTemplate, times(1)).convertAndSendToUser(
        eq("U1"), eq(UserEndPoint.MESSAGE.getName()), eq("payload"), headers.capture());
    assertEquals("sess-a1", headers.getValue().get(SimpMessageHeaderAccessor.SESSION_ID_HEADER));
  }

  @Test
  void sendUser_sendsOneFramePerSessionInSpace() {
    sessionRegistry.addSession("U1", "sess-a1", SPACE_A, null);
    sessionRegistry.addSession("U1", "sess-a2", SPACE_A, null);
    SpaceContext.set(SPACE_A);

    template.sendUser(UserEndPoint.EVENTS, SpaceTarget.CURRENT, "U1", "payload");

    ArgumentCaptor<Map<String, Object>> headers = ArgumentCaptor.forClass(Map.class);
    verify(messagingTemplate, times(2)).convertAndSendToUser(
        eq("U1"), eq(UserEndPoint.EVENTS.getName()), eq("payload"), headers.capture());
    List<Map<String, Object>> captured = headers.getAllValues();
    assertTrue(captured.stream()
        .map(h -> h.get(SimpMessageHeaderAccessor.SESSION_ID_HEADER))
        .toList()
        .containsAll(List.of("sess-a1", "sess-a2")));
  }

  @Test
  void sendUser_withoutSpaceContext_sendsNothing() {
    sessionRegistry.addSession("U1", "sess-a1", SPACE_A, null);

    template.sendUser(UserEndPoint.MESSAGE, SpaceTarget.CURRENT, "U1", "payload");

    verify(messagingTemplate, never()).convertAndSendToUser(anyString(), anyString(), any(), headersArg());
  }

  @Test
  void sendUser_whenNoSessionInSpace_sendsNothing() {
    sessionRegistry.addSession("U1", "sess-b1", SPACE_B, null);
    SpaceContext.set(SPACE_A);

    template.sendUser(UserEndPoint.MESSAGE, SpaceTarget.CURRENT, "U1", "payload");

    verify(messagingTemplate, never()).convertAndSendToUser(anyString(), anyString(), any(), headersArg());
  }

  @Test
  void sendUser_alwaysCarriesSessionIdHeader() {
    sessionRegistry.addSession("U1", "sess-a1", SPACE_A, null);
    SpaceContext.set(SPACE_A);

    template.sendUser(UserEndPoint.VOICE, SpaceTarget.CURRENT, "U1", "payload");

    ArgumentCaptor<Map<String, Object>> headers = ArgumentCaptor.forClass(Map.class);
    verify(messagingTemplate).convertAndSendToUser(
        eq("U1"), eq(UserEndPoint.VOICE.getName()), eq("payload"), headers.capture());
    // 不带该头时 resolver 会展开给该 uid 的全部 session，即跨空间串流
    assertTrue(headers.getValue().containsKey(SimpMessageHeaderAccessor.SESSION_ID_HEADER));
  }

  @Test
  void sendToOtherSpaces_reachesOnlySessionsOutsideMessageSpace() {
    sessionRegistry.addSession("U1", "sess-a1", SPACE_A, null);
    sessionRegistry.addSession("U1", "sess-b1", SPACE_B, null);
    SpaceContext.set(SPACE_B);

    template.sendUser(UserEndPoint.EVENTS, SpaceTarget.OTHER, "U1", "payload");

    ArgumentCaptor<Map<String, Object>> headers = ArgumentCaptor.forClass(Map.class);
    verify(messagingTemplate, times(1)).convertAndSendToUser(
        eq("U1"), eq(UserEndPoint.EVENTS.getName()), eq("payload"), headers.capture());
    assertEquals("sess-a1", headers.getValue().get(SimpMessageHeaderAccessor.SESSION_ID_HEADER));
  }

  @Test
  void sendUserAllSpaces_reachesSessionsInEverySpace() {
    sessionRegistry.addSession("U1", "sess-a1", SPACE_A, null);
    sessionRegistry.addSession("U1", "sess-b1", SPACE_B, null);

    // 不设 SpaceContext：ALL 不需要空间上下文，全部端都应收到
    template.sendUser(UserEndPoint.EVENTS, SpaceTarget.ALL, "U1", "payload");

    ArgumentCaptor<Map<String, Object>> headers = ArgumentCaptor.forClass(Map.class);
    verify(messagingTemplate, times(2)).convertAndSendToUser(
        eq("U1"), eq(UserEndPoint.EVENTS.getName()), eq("payload"), headers.capture());
    List<Map<String, Object>> captured = headers.getAllValues();
    assertTrue(captured.stream()
        .map(h -> h.get(SimpMessageHeaderAccessor.SESSION_ID_HEADER))
        .toList()
        .containsAll(List.of("sess-a1", "sess-b1")));
  }

  private static Map<String, Object> headersArg() {
    return any(Map.class);
  }
}
