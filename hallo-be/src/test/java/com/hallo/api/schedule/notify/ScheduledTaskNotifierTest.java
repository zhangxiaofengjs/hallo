package com.hallo.api.schedule.notify;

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

import com.hallo.api.common.dto.User;
import com.hallo.api.common.enums.UserScheduledTaskStatus;
import com.hallo.api.common.enums.UserType;
import com.hallo.api.common.vo.MarkdownSegment;
import com.hallo.api.components.ws.WsMessageSender;
import com.hallo.api.schedule.mapper.model.UserScheduledTaskModel;
import com.hallo.api.shared.mapper.model.GroupRepositoryModel;
import com.hallo.api.shared.mapper.model.MessageRepositoryModel;
import com.hallo.api.shared.repository.GroupMessageRepository;
import com.hallo.api.shared.repository.GroupRepository;
import com.hallo.api.shared.repository.UserGroupRepository;
import com.hallo.api.shared.repository.UserMessageRepository;
import com.hallo.fw.context.UserCache;

/**
 * 计划任务的机器人消息投递：群任务发到群并推全体成员；私聊任务发归属用户；
 * 回执一律走私聊。
 */
class ScheduledTaskNotifierTest {
  private static final long TASK_ID = 7L;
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
  private ScheduledTaskNotifier notifier;

  @BeforeEach
  void setUp() {
    userMessageRepository = mock(UserMessageRepository.class);
    groupMessageRepository = mock(GroupMessageRepository.class);
    groupRepository = mock(GroupRepository.class);
    userGroupRepository = mock(UserGroupRepository.class);
    wsMessageSender = mock(WsMessageSender.class);
    UserCache userCache = mock(UserCache.class);

    when(userCache.requireHalloBot()).thenReturn(new User().setId(BOT_ID).setUid(BOT_UID));
    when(userCache.getUser(OWNER_ID)).thenReturn(new User().setId(OWNER_ID).setUid(OWNER_UID));

    notifier = new ScheduledTaskNotifier(userCache, userMessageRepository, groupMessageRepository,
        groupRepository, userGroupRepository, wsMessageSender);
  }

  @Test
  void sendToTarget_groupTask_postsToGroupAndPushesMembers() {
    when(groupRepository.getGroup(GROUP_ID)).thenReturn(group());
    when(userGroupRepository.getGroupUserUids(GROUP_UID))
        .thenReturn(List.of(OWNER_UID, "U4", BOT_UID));

    notifier.sendToTarget(groupTask());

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
  void sendToTarget_userTask_sendsToOwner() {
    notifier.sendToTarget(userTask());

    ArgumentCaptor<MessageRepositoryModel> captor =
        ArgumentCaptor.forClass(MessageRepositoryModel.class);
    verify(userMessageRepository).add(captor.capture());
    // 提醒正文由 notifier 统一拼好，派发方只传任务
    assertEquals("⏰ **提醒时间到了**\n\n```喝水```",
        ((MarkdownSegment) captor.getValue().getContent().get(0)).getContent());
    verify(wsMessageSender).sendMessageEvent(eq(OWNER_UID), any());
    verifyNoInteractions(groupMessageRepository);
  }

  @Test
  void sendToTarget_groupGone_skips() {
    when(groupRepository.getGroup(GROUP_ID)).thenReturn(null);

    notifier.sendToTarget(groupTask());

    verifyNoInteractions(groupMessageRepository, userMessageRepository, wsMessageSender);
  }

  private UserScheduledTaskModel userTask() {
    return new UserScheduledTaskModel().setId(TASK_ID).setOwnerId(OWNER_ID)
        .setChatType(UserType.USER).setTargetId(OWNER_ID).setRequirement("喝水")
        .setCronExpression("0 0 9 * * ?").setStatus(UserScheduledTaskStatus.ACTIVE);
  }

  private UserScheduledTaskModel groupTask() {
    return new UserScheduledTaskModel().setId(TASK_ID).setOwnerId(OWNER_ID)
        .setChatType(UserType.GROUP).setTargetId(GROUP_ID).setRequirement("开会")
        .setCronExpression("0 0 9 * * ?").setStatus(UserScheduledTaskStatus.ACTIVE);
  }

  private GroupRepositoryModel group() {
    GroupRepositoryModel group = new GroupRepositoryModel();
    group.setId(GROUP_ID);
    group.setUid(GROUP_UID);
    return group;
  }
}
