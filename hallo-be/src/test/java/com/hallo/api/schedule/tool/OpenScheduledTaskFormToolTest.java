package com.hallo.api.schedule.tool;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.hallo.api.common.enums.UserScheduledTaskStatus;
import com.hallo.api.components.ai.AiToolContext;
import com.hallo.api.schedule.dto.request.AddScheduledTaskRequest;
import com.hallo.api.schedule.mapper.model.UserScheduledTaskModel;
import com.hallo.api.schedule.service.UserScheduledTaskScheduler;
import com.hallo.api.schedule.service.UserScheduledTaskService;
import com.hallo.api.shared.mapper.model.UserRepositoryModel;
import com.hallo.api.shared.repository.UserRepository;
import com.hallo.fw.exception.BizException;

/**
 * AI 新建计划任务工具：直接落库，并让机器人以秘书口吻回一条带提醒时间与内容的消息。
 */
class OpenScheduledTaskFormToolTest {
  private static final long USER_ID = 3L;
  private static final String USER_UID = "U3";
  private static final long TASK_ID = 7L;

  private UserRepository userRepository;
  private UserScheduledTaskService userScheduledTaskService;
  private UserScheduledTaskScheduler userScheduledTaskScheduler;
  private OpenScheduledTaskFormTool tool;

  @BeforeEach
  void setUp() {
    userRepository = mock(UserRepository.class);
    userScheduledTaskService = mock(UserScheduledTaskService.class);
    userScheduledTaskScheduler = mock(UserScheduledTaskScheduler.class);
    tool = new OpenScheduledTaskFormTool(userRepository, userScheduledTaskService,
        userScheduledTaskScheduler);
  }

  private UserRepositoryModel user() {
    UserRepositoryModel user = new UserRepositoryModel();
    user.setId(USER_ID);
    user.setUid(USER_UID);
    return user;
  }

  private UserScheduledTaskModel task(String timeZone) {
    return new UserScheduledTaskModel().setId(TASK_ID).setTimeZone(timeZone);
  }

  /** 正常路径：按触发用户落库，提醒目标与会话/时区都来自工具上下文 */
  @Test
  void call_savesTaskForContextUser() {
    when(userRepository.getUserByUid(USER_UID)).thenReturn(user());
    when(userScheduledTaskService.addTask(eq(USER_ID), any())).thenReturn(task("Asia/Tokyo"));
    // 2030-01-02 00:00 UTC = 2030-01-02 09:00 Asia/Tokyo
    when(userScheduledTaskScheduler.getNextFireTimeMillis(TASK_ID))
        .thenReturn(Instant.parse("2030-01-02T00:00:00Z").toEpochMilli());

    String result = tool.call(
        Map.of("requirement", "开会", "cronExpression", "0 0 9 * * ?"),
        Map.of(AiToolContext.USER_UID, USER_UID,
            AiToolContext.CHAT_TYPE, "GROUP",
            AiToolContext.CHAT_UID, "G88",
            AiToolContext.TIME_ZONE, "Asia/Tokyo"));

    ArgumentCaptor<AddScheduledTaskRequest> captor = ArgumentCaptor.forClass(AddScheduledTaskRequest.class);
    verify(userScheduledTaskService).addTask(eq(USER_ID), captor.capture());
    AddScheduledTaskRequest request = captor.getValue();
    assertEquals("开会", request.getRequirement());
    assertEquals("0 0 9 * * ?", request.getCronExpression());
    assertEquals(UserScheduledTaskStatus.ACTIVE, request.getStatus());
    assertEquals("GROUP", request.getChatType());
    assertEquals("G88", request.getTargetUid());
    assertEquals("Asia/Tokyo", request.getTimeZone());

    assertTrue(result.contains(
        "好的，提醒已经保存，我将会在 **2030年1月2日 09:00(日本时间)**，提醒您：**开会**"));
    assertTrue(result.contains("请只回复这一句"));
  }

  /** 常见时区用口语化名称：Asia/Shanghai → 北京时间 */
  @Test
  void call_usesFriendlyZoneLabel() {
    when(userRepository.getUserByUid(USER_UID)).thenReturn(user());
    when(userScheduledTaskService.addTask(eq(USER_ID), any())).thenReturn(task("Asia/Shanghai"));
    // 2030-01-02 00:00 UTC = 2030-01-02 08:00 Asia/Shanghai
    when(userScheduledTaskScheduler.getNextFireTimeMillis(TASK_ID))
        .thenReturn(Instant.parse("2030-01-02T00:00:00Z").toEpochMilli());

    String result = tool.call(
        Map.of("requirement", "开会", "cronExpression", "0 0 8 * * ?"),
        Map.of(AiToolContext.USER_UID, USER_UID));

    assertTrue(result.contains(
        "好的，提醒已经保存，我将会在 **2030年1月2日 08:00(北京时间)**，提醒您：**开会**"));
  }

  /** 取不到下次触发时间时仍回一条按时提醒的确认 */
  @Test
  void call_withoutNextFireTime_stillConfirms() {
    when(userRepository.getUserByUid(USER_UID)).thenReturn(user());
    when(userScheduledTaskService.addTask(eq(USER_ID), any())).thenReturn(task("Asia/Tokyo"));
    when(userScheduledTaskScheduler.getNextFireTimeMillis(TASK_ID)).thenReturn(null);

    String result = tool.call(
        Map.of("requirement", "开会", "cronExpression", "0 0 9 * * ?"),
        Map.of(AiToolContext.USER_UID, USER_UID));

    assertTrue(result.contains("好的，提醒已经保存，我会按时提醒您：**开会**"));
  }

  /** 没有时间规则就不落库，让模型先向用户问清楚 */
  @Test
  void call_withoutCron_asksForTime() {
    String result = tool.call(
        Map.of("requirement", "开会"),
        Map.of(AiToolContext.USER_UID, USER_UID));

    assertTrue(result.contains("补充提醒时间"));
    verifyNoInteractions(userScheduledTaskService);
  }

  /** 没有提醒内容就不落库 */
  @Test
  void call_withoutRequirement_asksForContent() {
    String result = tool.call(Map.of(), Map.of(AiToolContext.USER_UID, USER_UID));

    assertTrue(result.contains("补充提醒内容"));
    verifyNoInteractions(userScheduledTaskService);
  }

  /** 上下文里的用户找不到：不落库 */
  @Test
  void call_withUnknownUser_doesNotSave() {
    when(userRepository.getUserByUid(USER_UID)).thenReturn(null);

    String result = tool.call(
        Map.of("requirement", "开会", "cronExpression", "0 0 9 * * ?"),
        Map.of(AiToolContext.USER_UID, USER_UID));

    assertTrue(result.contains("无法确定当前用户"));
    verifyNoInteractions(userScheduledTaskService);
  }

  /** 业务校验失败（如 cron 不合法）把原因交给模型回复用户 */
  @Test
  void call_whenServiceRejects_returnsReason() {
    when(userRepository.getUserByUid(USER_UID)).thenReturn(user());
    when(userScheduledTaskService.addTask(eq(USER_ID), any()))
        .thenThrow(new BizException("Cron 表达式不合法: bad"));

    String result = tool.call(
        Map.of("requirement", "开会", "cronExpression", "bad"),
        Map.of(AiToolContext.USER_UID, USER_UID));

    assertTrue(result.contains("保存失败：Cron 表达式不合法: bad"));
  }
}
