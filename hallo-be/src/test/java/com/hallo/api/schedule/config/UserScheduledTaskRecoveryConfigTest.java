package com.hallo.api.schedule.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.hallo.api.common.enums.UserScheduledTaskStatus;
import com.hallo.api.schedule.mapper.model.UserScheduledTaskModel;
import com.hallo.api.schedule.repository.UserScheduledTaskRepository;
import com.hallo.api.schedule.service.UserScheduledTaskScheduler;
import com.hallo.api.shared.mapper.model.SpaceRepositoryModel;
import com.hallo.api.shared.repository.SpaceRepository;
import com.hallo.fw.context.SpaceContext;

/**
 * 启动恢复：已无后续触发时刻的 ACTIVE 任务要标记为已失效，不再注册；其余正常注册。
 */
class UserScheduledTaskRecoveryConfigTest {
  private static final long SPACE_ID = 10L;
  private static final String SPACE_UID = "S1";

  private UserScheduledTaskScheduler scheduler;
  private UserScheduledTaskRepository repository;
  private SpaceRepository spaceRepository;
  private UserScheduledTaskRecoveryConfig config;

  @BeforeEach
  void setUp() {
    scheduler = mock(UserScheduledTaskScheduler.class);
    repository = mock(UserScheduledTaskRepository.class);
    spaceRepository = mock(SpaceRepository.class);
    config = new UserScheduledTaskRecoveryConfig(scheduler, repository, spaceRepository);
  }

  @AfterEach
  void tearDown() {
    SpaceContext.clear();
  }

  @Test
  void onApplicationReady_expiresTasksWithoutFutureFire() throws Exception {
    UserScheduledTaskModel expired = task(1L, "0 0 9 1 1 ? 2020");
    UserScheduledTaskModel active = task(2L, "0 0 9 * * ?");
    when(repository.getList(any())).thenReturn(List.of(expired, active));
    when(scheduler.hasNextFireTime(expired)).thenReturn(false);
    when(scheduler.hasNextFireTime(active)).thenReturn(true);
    when(spaceRepository.getSpace(SPACE_ID)).thenReturn(space());

    config.onApplicationReady();

    // 过期任务不再注册；正常任务照常注册
    verify(scheduler, never()).register(expired);
    verify(scheduler).register(active);

    ArgumentCaptor<UserScheduledTaskModel> captor =
        ArgumentCaptor.forClass(UserScheduledTaskModel.class);
    verify(repository).update(captor.capture());
    assertEquals(UserScheduledTaskStatus.EXPIRED, captor.getValue().getStatus());
    assertEquals(Long.valueOf(0L), captor.getValue().getUpdatedUserId());
  }

  private UserScheduledTaskModel task(long id, String cron) {
    return new UserScheduledTaskModel().setId(id).setSpaceId(SPACE_ID)
        .setCronExpression(cron).setStatus(UserScheduledTaskStatus.ACTIVE);
  }

  private SpaceRepositoryModel space() {
    SpaceRepositoryModel space = new SpaceRepositoryModel();
    space.setId(SPACE_ID);
    space.setUid(SPACE_UID);
    return space;
  }
}
