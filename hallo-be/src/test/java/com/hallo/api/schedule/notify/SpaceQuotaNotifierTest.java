package com.hallo.api.schedule.notify;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.hallo.api.common.enums.UserType;
import com.hallo.api.components.bot.HalloBotMessageSender;
import com.hallo.api.schedule.mapper.model.SpaceNotifyUserModel;
import com.hallo.api.schedule.mapper.model.SpaceQuotaWarningModel;
import com.hallo.fw.context.SpaceContext;

/**
 * 空间配额告警：消息按空间隔离，必须在目标空间上下文内发送；单个接收人失败不影响其他人。
 */
class SpaceQuotaNotifierTest {

  @AfterEach
  void tearDown() {
    SpaceContext.clear();
  }

  @Test
  void notifySpace_sendsBotMessageWithinTargetSpaceContext() {
    HalloBotMessageSender sender = mock(HalloBotMessageSender.class);
    // 每条消息都必须落在目标空间上下文里，否则 UserMessageRepository.add 会抛错
    doAnswer(invocation -> {
      assertEquals(Long.valueOf(7L), SpaceContext.requireSpaceId());
      assertEquals("S7", SpaceContext.requireSpaceUid());
      return null;
    }).when(sender).send(eq(UserType.USER), anyLong(), anyString());

    SpaceQuotaNotifier notifier = new SpaceQuotaNotifier(sender);

    notifier.notifySpace(warning(), users(), 90);

    ArgumentCaptor<String> captor = ArgumentCaptor.forClass(String.class);
    verify(sender, times(2)).send(eq(UserType.USER), anyLong(), captor.capture());
    String markdown = captor.getAllValues().get(0);
    assertTrue(markdown.contains("空间A"));
    assertTrue(markdown.contains("92%"));
  }

  @Test
  void notifySpace_continuesWhenOneUserFails() {
    HalloBotMessageSender sender = mock(HalloBotMessageSender.class);
    doThrow(new IllegalStateException("boom")).when(sender).send(eq(UserType.USER), eq(9L),
        anyString());

    SpaceQuotaNotifier notifier = new SpaceQuotaNotifier(sender);

    notifier.notifySpace(warning(), users(), 90);

    verify(sender).send(eq(UserType.USER), eq(9L), anyString());
    verify(sender).send(eq(UserType.USER), eq(1L), anyString());
  }

  @Test
  void notifySpace_withoutUsers_skipsSending() {
    HalloBotMessageSender sender = mock(HalloBotMessageSender.class);

    new SpaceQuotaNotifier(sender).notifySpace(warning(), List.of(), 90);

    verify(sender, times(0)).send(any(), anyLong(), anyString());
  }

  private SpaceQuotaWarningModel warning() {
    return new SpaceQuotaWarningModel()
        .setSpaceId(7L).setSpaceUid("S7").setName("空间A")
        .setUsedBytes(9L * 1024 * 1024 * 1024)
        .setQuotaBytes(10L * 1024 * 1024 * 1024)
        .setUsagePercent(92);
  }

  private List<SpaceNotifyUserModel> users() {
    return List.of(
        new SpaceNotifyUserModel().setUserId(9L),
        new SpaceNotifyUserModel().setUserId(1L));
  }
}
