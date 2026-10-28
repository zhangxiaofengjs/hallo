package com.hallo.api.schedule.job;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.Date;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.quartz.JobDataMap;
import org.quartz.JobDetail;
import org.quartz.JobExecutionContext;
import org.quartz.JobKey;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;

import com.hallo.api.common.constants.HalloConstants;
import com.hallo.api.common.enums.UserScheduledTaskStatus;
import com.hallo.api.common.enums.UserType;
import com.hallo.api.schedule.mapper.model.UserScheduledTaskModel;
import com.hallo.api.schedule.mapper.parameter.UserScheduledTaskParam;
import com.hallo.api.schedule.notify.UserScheduledTaskNotifier;
import com.hallo.api.schedule.repository.UserScheduledTaskRepository;
import com.hallo.api.schedule.service.UserScheduledTaskScheduler;
import com.hallo.api.shared.mapper.model.SpaceRepositoryModel;
import com.hallo.api.shared.repository.SpaceRepository;
import com.hallo.batch.job.BaseBatchJob;
import com.hallo.batch.mapper.model.BatchJobExecutionLogModel;
import com.hallo.batch.repository.BatchJobExecutionLogRepository;
import com.hallo.fw.context.SpaceContext;
import com.hallo.fw.context.SpaceScope;

/**
 * 派发作业：作业线程没有请求上下文，派发前必须按作业参数里的空间ID 取到空间、
 * 回放 {@link SpaceContext}，查询与发送才都落在这个空间。
 */
class UserScheduledTaskDispatchJobSpaceTest {
  private static final long SPACE_ID = 10L;
  private static final String SPACE_UID = "S1";
  private static final long TASK_ID = 7L;
  private static final long TARGET_USER_ID = 3L;

  private UserScheduledTaskRepository taskRepository;
  private SpaceRepository spaceRepository;
  private UserScheduledTaskNotifier notifier;
  private UserScheduledTaskScheduler scheduler;
  private UserScheduledTaskDispatchJob job;

  @BeforeEach
  void setUp() {
    taskRepository = mock(UserScheduledTaskRepository.class);
    spaceRepository = mock(SpaceRepository.class);
    notifier = mock(UserScheduledTaskNotifier.class);
    scheduler = mock(UserScheduledTaskScheduler.class);

    job = new UserScheduledTaskDispatchJob();
    ReflectionTestUtils.setField(job, "userScheduledTaskRepository", taskRepository);
    ReflectionTestUtils.setField(job, "spaceRepository", spaceRepository);
    ReflectionTestUtils.setField(job, "userScheduledTaskNotifier", notifier);
    ReflectionTestUtils.setField(job, "userScheduledTaskScheduler", scheduler);

    when(spaceRepository.getSpace(SPACE_ID)).thenReturn(space());
  }

  @AfterEach
  void tearDown() {
    SpaceContext.clear();
  }

  @Test
  void doExecute_replaysTaskSpaceAndRestoresIt() throws Exception {
    AtomicReference<SpaceScope> scopeDuringQuery = new AtomicReference<>();
    when(taskRepository.getList(any())).thenAnswer(invocation -> {
      scopeDuringQuery.set(SpaceContext.current());
      return List.of(activeTask());
    });

    assertNull(SpaceContext.current());
    job.doExecute(context(jobDataMap()), jobParam());

    // 空间 uid 没进作业参数，是由空间ID 查出来的
    assertEquals(new SpaceScope(SPACE_ID, SPACE_UID), scopeDuringQuery.get());
    assertNull(SpaceContext.current());
    // 回查任务时按空间限定，不会读到别的空间的同 id 任务
    ArgumentCaptor<UserScheduledTaskParam> queryCaptor = ArgumentCaptor.forClass(UserScheduledTaskParam.class);
    verify(taskRepository).getList(queryCaptor.capture());
    assertEquals(Long.valueOf(SPACE_ID), queryCaptor.getValue().getSpaceId());
    verify(notifier).sendToTarget(any());
  }

  /** 一次性任务：本次执行后没有下一次触发，标记为已失效并摘除作业 */
  @Test
  void doExecute_marksOneShotTaskExpired() throws Exception {
    when(taskRepository.getList(any())).thenReturn(List.of(activeTask()));
    JobExecutionContext context = context(jobDataMap());
    when(context.getNextFireTime()).thenReturn(null);

    job.doExecute(context, jobParam());

    ArgumentCaptor<UserScheduledTaskModel> captor = ArgumentCaptor.forClass(UserScheduledTaskModel.class);
    verify(taskRepository).update(captor.capture());
    assertEquals(UserScheduledTaskStatus.EXPIRED, captor.getValue().getStatus());
    assertEquals(Long.valueOf(0L), captor.getValue().getUpdatedUserId());
    verify(scheduler).unregister(TASK_ID);
  }

  /** 循环任务：还有下一次触发，状态保持不变 */
  @Test
  void doExecute_keepsRepeatingTaskActive() throws Exception {
    when(taskRepository.getList(any())).thenReturn(List.of(activeTask()));

    job.doExecute(context(jobDataMap()), jobParam());

    verify(taskRepository, never()).update(any());
    verify(scheduler, never()).unregister(any());
  }

  @Test
  void doExecute_skipsWhenTaskIdMissing() throws Exception {
    job.doExecute(context(jobDataMap()), jobParam().setTaskId(null));

    verifyNoInteractions(taskRepository, notifier);
    verify(spaceRepository, org.mockito.Mockito.never()).getSpace(any(Long.class));
  }

  @Test
  void doExecute_skipsWhenSpaceIdMissing() throws Exception {
    job.doExecute(context(jobDataMap()), jobParam().setSpaceId(null));

    verifyNoInteractions(taskRepository, notifier);
    verify(spaceRepository, org.mockito.Mockito.never()).getSpace(any(Long.class));
  }

  /** 空间被删了：这条提醒无处可发，跳过即可，不抛异常打断作业 */
  @Test
  void doExecute_skipsWhenSpaceGone() throws Exception {
    when(spaceRepository.getSpace(SPACE_ID)).thenReturn(null);

    job.doExecute(context(jobDataMap()), jobParam());

    verify(spaceRepository).getSpace(SPACE_ID);
    verifyNoInteractions(taskRepository, notifier);
    assertNull(SpaceContext.current());
  }

  /**
   * 走框架的 execute 入口跑一遍：用户任务的触发器没有 definitionId，
   * 基类不能因此抛 ClassCastException（那样永远进不了 doExecute）。
   */
  @Test
  void execute_runsWithoutDefinitionId() throws Exception {
    when(taskRepository.getList(any())).thenReturn(List.of(activeTask()));
    BatchJobExecutionLogRepository logRepository = mock(BatchJobExecutionLogRepository.class);
    ReflectionTestUtils.setField(job, "batchJobExecutionLogRepository", logRepository);
    ReflectionTestUtils.setField(job, "eventPublisher", mock(ApplicationEventPublisher.class));

    job.execute(context(jobDataMap()));

    ArgumentCaptor<BatchJobExecutionLogModel> logCaptor = ArgumentCaptor.forClass(BatchJobExecutionLogModel.class);
    verify(logRepository).add(logCaptor.capture());
    assertNull(logCaptor.getValue().getDefinitionId());
    verify(notifier).sendToTarget(any());
  }

  private UserScheduledTaskModel activeTask() {
    return new UserScheduledTaskModel().setId(TASK_ID).setSpaceId(SPACE_ID).setOwnerId(TARGET_USER_ID)
        .setChatType(UserType.USER).setTargetId(TARGET_USER_ID).setRequirement("喝水")
        .setCronExpression("0 0 9 * * ?").setStatus(UserScheduledTaskStatus.ACTIVE);
  }

  private SpaceRepositoryModel space() {
    SpaceRepositoryModel space = new SpaceRepositoryModel();
    space.setId(SPACE_ID);
    space.setUid(SPACE_UID);
    return space;
  }

  private UserScheduledTaskDispatchJobParam jobParam() {
    return new UserScheduledTaskDispatchJobParam().setTaskId(TASK_ID).setSpaceId(SPACE_ID);
  }

  private JobDataMap jobDataMap() {
    JobDataMap dataMap = new JobDataMap();
    dataMap.put(BaseBatchJob.KEY_PARAM, jobParam());
    return dataMap;
  }

  private JobExecutionContext context(JobDataMap dataMap) {
    JobExecutionContext context = mock(JobExecutionContext.class);
    JobDetail jobDetail = mock(JobDetail.class);
    when(context.getJobDetail()).thenReturn(jobDetail);
    when(jobDetail.getKey())
        .thenReturn(JobKey.jobKey("USER_TASK_" + TASK_ID, HalloConstants.USER_TASK_JOB_GROUP));
    when(context.getMergedJobDataMap()).thenReturn(dataMap);
    // 默认是循环任务：本次执行后还有下一次触发
    when(context.getNextFireTime()).thenReturn(new Date(System.currentTimeMillis() + 60_000L));
    return context;
  }
}
