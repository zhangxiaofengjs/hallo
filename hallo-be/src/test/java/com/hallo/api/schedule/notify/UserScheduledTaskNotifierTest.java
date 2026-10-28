package com.hallo.api.schedule.notify;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.hallo.api.common.enums.UserScheduledTaskStatus;
import com.hallo.api.common.enums.UserType;
import com.hallo.api.components.bot.HalloBotMessageSender;
import com.hallo.api.schedule.mapper.model.UserScheduledTaskModel;

/**
 * 用户计划任务：只负责文案与目标选择，实际投递交给 hallobot 共通层。
 */
class UserScheduledTaskNotifierTest {
  private static final long TASK_ID = 7L;
  private static final long OWNER_ID = 3L;
  private static final long GROUP_ID = 88L;

  private HalloBotMessageSender sender;
  private UserScheduledTaskNotifier notifier;

  @BeforeEach
  void setUp() {
    sender = mock(HalloBotMessageSender.class);
    notifier = new UserScheduledTaskNotifier(sender);
  }

  @Test
  void sendToTarget_userTask_sendsPrivateMessageToOwner() {
    notifier.sendToTarget(userTask());

    verify(sender).send(UserType.USER, OWNER_ID, "⏰ **提醒**\n\n---\n\n喝水");
    verifyNoMoreInteractions(sender);
  }

  @Test
  void sendToTarget_groupTask_sendsToGroup() {
    notifier.sendToTarget(groupTask());

    verify(sender).send(UserType.GROUP, GROUP_ID, "⏰ **提醒**\n\n---\n\n开会");
    verifyNoMoreInteractions(sender);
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
}
