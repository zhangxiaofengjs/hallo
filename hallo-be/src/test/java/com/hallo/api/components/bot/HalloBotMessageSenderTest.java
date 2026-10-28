package com.hallo.api.components.bot;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.hallo.api.common.dto.Message;
import com.hallo.api.common.dto.User;
import com.hallo.api.common.enums.UserType;
import com.hallo.api.common.vo.MarkdownSegment;
import com.hallo.api.common.vo.MentionSegment;
import com.hallo.api.common.vo.MessageSegment;
import com.hallo.api.components.ws.WsMessageSender;
import com.hallo.api.shared.mapper.model.GroupRepositoryModel;
import com.hallo.api.shared.mapper.model.MessageRepositoryModel;
import com.hallo.api.shared.repository.GroupMessageRepository;
import com.hallo.api.shared.repository.GroupRepository;
import com.hallo.api.shared.repository.UserGroupRepository;
import com.hallo.api.shared.repository.UserMessageRepository;
import com.hallo.fw.context.UserCache;

/**
 * hallobot 消息投递：按 chatType 分流；私聊落用户消息并推送，群聊落群消息、推进机器人已读并推送全体成员。
 */
class HalloBotMessageSenderTest {
  private static final long OWNER_ID = 3L;
  private static final String OWNER_UID = "U3";
  private static final long GROUP_ID = 88L;
  private static final String GROUP_UID = "G1";
  private static final long BOT_ID = 9L;
  private static final String BOT_UID = "BOT";

  private UserMessageRepository userMessageRepository;
  private GroupMessageRepository groupMessageRepository;
  private GroupRepository groupRepository;
  private UserGroupRepository userGroupRepository;
  private WsMessageSender wsMessageSender;
  private UserCache userCache;
  private HalloBotMessageSender sender;

  @BeforeEach
  void setUp() {
    userMessageRepository = mock(UserMessageRepository.class);
    groupMessageRepository = mock(GroupMessageRepository.class);
    groupRepository = mock(GroupRepository.class);
    userGroupRepository = mock(UserGroupRepository.class);
    wsMessageSender = mock(WsMessageSender.class);
    userCache = mock(UserCache.class);

    when(userCache.requireHalloBot()).thenReturn(new User().setId(BOT_ID).setUid(BOT_UID));
    when(userCache.getUser(OWNER_ID)).thenReturn(new User().setId(OWNER_ID).setUid(OWNER_UID));

    sender = new HalloBotMessageSender(userCache, userMessageRepository, groupMessageRepository,
        groupRepository, userGroupRepository, wsMessageSender);
  }

  @Test
  void send_user_persistsPrivateMessageAndPushes() {
    sender.send(UserType.USER, OWNER_ID, "内容");

    ArgumentCaptor<MessageRepositoryModel> captor =
        ArgumentCaptor.forClass(MessageRepositoryModel.class);
    verify(userMessageRepository).add(captor.capture());
    assertEquals(Long.valueOf(OWNER_ID), captor.getValue().getToId());
    assertEquals(Long.valueOf(BOT_ID), captor.getValue().getFromId());
    assertEquals("内容", ((MarkdownSegment) captor.getValue().getContent().get(0)).getContent());
    verify(wsMessageSender).sendMessageEvent(eq(OWNER_UID), any());
    verifyNoInteractions(groupMessageRepository);
  }

  @Test
  void send_userGone_skips() {
    when(userCache.getUser(404L)).thenReturn(null);

    sender.send(UserType.USER, 404L, "内容");

    verifyNoInteractions(userMessageRepository, wsMessageSender);
  }

  @Test
  void send_group_postsToGroupAndPushesMembers() {
    when(groupRepository.getGroup(GROUP_ID)).thenReturn(group());
    when(userGroupRepository.getGroupUserUids(GROUP_UID))
        .thenReturn(List.of(OWNER_UID, "U4", BOT_UID));

    sender.send(UserType.GROUP, GROUP_ID, "通知");

    ArgumentCaptor<MessageRepositoryModel> captor =
        ArgumentCaptor.forClass(MessageRepositoryModel.class);
    verify(groupMessageRepository).add(captor.capture());
    assertEquals(Long.valueOf(GROUP_ID), captor.getValue().getToId());
    assertEquals(Long.valueOf(BOT_ID), captor.getValue().getFromId());
    verify(groupMessageRepository).addLastRead(eq(GROUP_ID), eq(BOT_ID), any());
    // 推给 2 个成员，排除机器人自己
    verify(wsMessageSender, times(2)).sendMessageEvent(anyString(), any());
    verifyNoInteractions(userMessageRepository);
  }

  @Test
  void send_groupGone_skips() {
    when(groupRepository.getGroup(GROUP_ID)).thenReturn(null);

    sender.send(UserType.GROUP, GROUP_ID, "通知");

    verifyNoInteractions(groupMessageRepository, userMessageRepository, wsMessageSender);
  }

  @Test
  void send_withoutChatType_skips() {
    sender.send(null, OWNER_ID, "内容");

    verifyNoInteractions(userMessageRepository, groupMessageRepository, wsMessageSender);
  }

  @Test
  void send_withoutTarget_skips() {
    sender.send(UserType.USER, null, "内容");

    verifyNoInteractions(userMessageRepository, groupMessageRepository, wsMessageSender);
  }

  @Test
  void send_messageOverload_keepsOriginalSegments() {
    List<MessageSegment> content = List.of(
        new MentionSegment(OWNER_UID, "用户3"),
        new MarkdownSegment("收到"));
    Message reply = new Message();
    reply.setContent(content);

    sender.send(UserType.USER, OWNER_ID, reply);

    ArgumentCaptor<MessageRepositoryModel> captor =
        ArgumentCaptor.forClass(MessageRepositoryModel.class);
    verify(userMessageRepository).add(captor.capture());
    assertEquals(content, captor.getValue().getContent());
    verify(wsMessageSender).sendMessageEvent(eq(OWNER_UID), any());
  }

  @Test
  void send_messageOverloadWithoutContent_skips() {
    sender.send(UserType.USER, OWNER_ID, (Message) null);

    verifyNoInteractions(userMessageRepository, groupMessageRepository, wsMessageSender);
  }

  private GroupRepositoryModel group() {
    GroupRepositoryModel group = new GroupRepositoryModel();
    group.setId(GROUP_ID);
    group.setUid(GROUP_UID);
    return group;
  }
}
