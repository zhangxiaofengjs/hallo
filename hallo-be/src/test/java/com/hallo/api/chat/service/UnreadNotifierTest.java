package com.hallo.api.chat.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.hallo.api.common.dto.Message;
import com.hallo.api.common.dto.MessageUserRef;
import com.hallo.api.common.dto.User;
import com.hallo.api.common.enums.UserType;
import com.hallo.api.components.ws.WsMessageSender;
import com.hallo.api.shared.mapper.model.UserGroupRepositoryModel;
import com.hallo.api.shared.repository.GroupMessageRepository;
import com.hallo.api.shared.repository.UserGroupRepository;
import com.hallo.api.shared.repository.UserMessageRepository;
import com.hallo.fw.config.websocket.SpaceTarget;
import com.hallo.fw.config.websocket.UserSessionRegistry;
import com.hallo.fw.context.SpaceContext;
import com.hallo.fw.context.SpaceScope;
import com.hallo.fw.context.UserCache;

class UnreadNotifierTest {
  private static final SpaceScope SPACE_A = new SpaceScope(10L, "SA");
  private static final SpaceScope SPACE_B = new SpaceScope(20L, "SB");

  private WsMessageSender wsMessageSender;
  private UserCache userCache;
  private UserMessageRepository userMessageRepository;
  private GroupMessageRepository groupMessageRepository;
  private UserGroupRepository userGroupRepository;
  private UserSessionRegistry sessionRegistry;
  private UnreadNotifier notifier;

  @BeforeEach
  void setUp() {
    wsMessageSender = mock(WsMessageSender.class);
    userCache = mock(UserCache.class);
    when(userCache.getUser("U1")).thenReturn(new User().setId(1L).setUid("U1"));
    userMessageRepository = mock(UserMessageRepository.class);
    groupMessageRepository = mock(GroupMessageRepository.class);
    userGroupRepository = mock(UserGroupRepository.class);
    sessionRegistry = new UserSessionRegistry();
    notifier = new UnreadNotifier(wsMessageSender, userCache, userMessageRepository,
        groupMessageRepository, userGroupRepository, sessionRegistry);
  }

  @AfterEach
  void tearDown() {
    SpaceContext.clear();
  }

  private Message messageFromOther() {
    Message message = new Message();
    message.setFrom(new MessageUserRef().setUid("U2").setType(UserType.USER));
    message.setTo(new MessageUserRef().setUid("U1").setType(UserType.USER));
    return message;
  }

  @Test
  void notifyRecipient_skipsWhenNoSessionOutsideMessageSpace() {
    sessionRegistry.addSession("U1", "sess-a1", SPACE_A, null);
    SpaceContext.set(SPACE_A);

    notifier.notifyRecipient("U1", messageFromOther());

    verify(wsMessageSender, never()).sendUserEvent(anyString(), any(), any());
    verify(userMessageRepository, never()).countUnread(any());
  }

  @Test
  void notifyRecipient_skipsWhenRecipientOffline() {
    SpaceContext.set(SPACE_A);

    notifier.notifyRecipient("U1", messageFromOther());

    verify(wsMessageSender, never()).sendUserEvent(anyString(), any(), any());
    verify(userMessageRepository, never()).countUnread(any());
  }

  @Test
  void notifyRecipient_sendsCountWhenSessionOutsideMessageSpace() {
    sessionRegistry.addSession("U1", "sess-a1", SPACE_A, null);
    sessionRegistry.addSession("U1", "sess-b1", SPACE_B, null);
    SpaceContext.set(SPACE_B);
    when(userMessageRepository.countUnread(1L)).thenReturn(3L);
    UserGroupRepositoryModel membership = new UserGroupRepositoryModel();
    membership.setGroupId(77L);
    when(userGroupRepository.getUserGroupList(any())).thenReturn(List.of(membership));
    when(groupMessageRepository.countUnreadAfter(any(), any())).thenReturn(2L);

    notifier.notifyRecipient("U1", messageFromOther());

    ArgumentCaptor<Object> payload = ArgumentCaptor.forClass(Object.class);
    verify(wsMessageSender).sendUserEvent(eq("U1"), eq(SpaceTarget.OTHER), payload.capture());
    Map<String, Object> p = (Map<String, Object>) payload.getValue();
    assertEquals("SPACE_UNREAD", p.get("eventType"));
    assertEquals("SB", p.get("spaceUid"));
    assertEquals(5, p.get("unread"));
  }
}
