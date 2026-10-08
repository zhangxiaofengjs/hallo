package com.hallo.api.chat.handler;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.hallo.api.common.dto.User;
import com.hallo.api.components.ws.WsMessageSender;
import com.hallo.api.shared.mapper.GroupRepositoryMapper;
import com.hallo.api.shared.mapper.model.GroupRepositoryModel;
import com.hallo.api.shared.mapper.model.SpaceRepositoryModel;
import com.hallo.api.shared.repository.GroupMessageRepository;
import com.hallo.api.shared.repository.SpaceRepository;
import com.hallo.api.shared.repository.UserGroupRepository;
import com.hallo.api.webhook.dto.WebhookEvent;
import com.hallo.fw.context.SpaceContext;
import com.hallo.fw.context.UserCache;

/**
 * webhook MSG_SEND 跑在 {@code @Async("webhookExecutor")} 线程上，那里没有请求上下文：
 * 空间只能先从目标群组反查出来再回放，否则落库与查群成员都会因 {@code SpaceContext} 未设置而
 * 抛错，消息根本进不了群。
 */
class MsgSendWebhookHandlerSpaceTest {

  private static final String GROUP_UID = "e0b302dc-bd34-4fb7-afdd-78eac8606db7";

  private MsgSendPayloadParser payloadParser;
  private GroupRepositoryMapper groupRepositoryMapper;
  private SpaceRepository spaceRepository;
  private GroupMessageRepository groupMessageRepository;
  private UserGroupRepository userGroupRepository;
  private AtomicLong spaceIdSeenOnPersist;
  private AtomicLong spaceIdSeenOnMemberQuery;

  @BeforeEach
  void setUp() {
    payloadParser = mock(MsgSendPayloadParser.class);
    groupRepositoryMapper = mock(GroupRepositoryMapper.class);
    spaceRepository = mock(SpaceRepository.class);
    groupMessageRepository = mock(GroupMessageRepository.class);
    userGroupRepository = mock(UserGroupRepository.class);
    spaceIdSeenOnPersist = new AtomicLong();
    spaceIdSeenOnMemberQuery = new AtomicLong();
  }

  @AfterEach
  void tearDown() {
    SpaceContext.clear();
  }

  private MsgSendWebhookHandler handler() {
    UserCache userCache = mock(UserCache.class);
    when(userCache.requireHalloBot()).thenReturn(new User().setId(99L).setUid("BOT"));
    return new MsgSendWebhookHandler(payloadParser, groupRepositoryMapper, spaceRepository,
        groupMessageRepository, userGroupRepository, mock(WsMessageSender.class), userCache);
  }

  private WebhookEvent event() {
    WebhookEvent event = new WebhookEvent();
    event.setCaller(GROUP_UID);
    return event;
  }

  private void stubGroupSpace() {
    GroupRepositoryModel groupRow = new GroupRepositoryModel();
    groupRow.setId(7L);
    groupRow.setUid(GROUP_UID);
    groupRow.setSpaceId(20L);
    when(groupRepositoryMapper.getGroupList(any())).thenReturn(List.of(groupRow));
    SpaceRepositoryModel space = new SpaceRepositoryModel();
    space.setId(20L);
    space.setUid("SB");
    when(spaceRepository.getList(any())).thenReturn(List.of(space));
  }

  private void stubPayload() {
    GroupRepositoryModel group = new GroupRepositoryModel();
    group.setId(7L);
    group.setUid(GROUP_UID);
    group.setName("群");
    MsgSendPayload payload = new MsgSendPayload();
    payload.setContent("hello");
    payload.setGroup(group);
    when(payloadParser.parse(any())).thenReturn(payload);
  }

  @Test
  void handle_playsBackGroupSpaceForPersistAndMemberQuery() {
    stubGroupSpace();
    stubPayload();
    doAnswer(invocation -> {
      spaceIdSeenOnPersist.set(SpaceContext.requireSpaceId());
      return null;
    }).when(groupMessageRepository).add(any());
    when(userGroupRepository.getUserGroupList(any())).thenAnswer(invocation -> {
      spaceIdSeenOnMemberQuery.set(SpaceContext.requireSpaceId());
      return new ArrayList<>();
    });

    handler().handle(event());

    assertEquals(20L, spaceIdSeenOnPersist.get());
    assertEquals(20L, spaceIdSeenOnMemberQuery.get());
  }

  @Test
  void handle_clearsSpaceContextAfterwards() {
    stubGroupSpace();
    stubPayload();
    when(userGroupRepository.getUserGroupList(any())).thenReturn(new ArrayList<>());

    handler().handle(event());

    assertNull(SpaceContext.current());
  }

  @Test
  void handle_failsWhenGroupSpaceUnknown() {
    when(groupRepositoryMapper.getGroupList(any())).thenReturn(new ArrayList<>());

    assertThrows(RuntimeException.class, () -> handler().handle(event()));

    assertNull(SpaceContext.current());
  }
}
