package com.hallo.api.schedule.job;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import com.hallo.api.common.enums.SystemConfigKey;
import com.hallo.api.schedule.mapper.SpaceUsageStatMapper;
import com.hallo.api.schedule.mapper.model.SpaceNotifyUserModel;
import com.hallo.api.schedule.mapper.model.SpaceQuotaWarningModel;
import com.hallo.api.schedule.notify.SpaceQuotaNotifier;
import com.hallo.api.shared.repository.SystemConfigRepository;
import com.hallo.batch.job.BatchJobParam;

/**
 * 空间用量统计作业：先触发一次全量回填（统计口径在 mapper SQL 里），再对超阈值空间发告警。
 */
class SpaceUsageStatJobTest {

  private static final long DEFAULT_QUOTA = 10L * 1024 * 1024 * 1024;

  @Test
  void doExecute_refreshesUsageAndNotifiesWarnings() throws Exception {
    SpaceUsageStatMapper mapper = mock(SpaceUsageStatMapper.class);
    SystemConfigRepository configRepository = mock(SystemConfigRepository.class);
    SpaceQuotaNotifier notifier = mock(SpaceQuotaNotifier.class);
    when(mapper.refreshSpaceUsage()).thenReturn(3);
    when(configRepository.getValue(SystemConfigKey.SPACE_QUOTA_WARN_PERCENT.getKey(), 90))
        .thenReturn(90);
    when(configRepository.getValue(SystemConfigKey.SPACE_DEFAULT_QUOTA_BYTES.getKey(), DEFAULT_QUOTA))
        .thenReturn(1024L);
    SpaceQuotaWarningModel warning = new SpaceQuotaWarningModel()
        .setSpaceId(7L).setSpaceUid("S7").setName("空间A")
        .setUsedBytes(1000L).setQuotaBytes(1024L).setUsagePercent(98);
    when(mapper.getQuotaWarnings(90, 1024L)).thenReturn(List.of(warning));
    List<SpaceNotifyUserModel> users = List.of(
        new SpaceNotifyUserModel().setUserId(9L),
        new SpaceNotifyUserModel().setUserId(1L));
    when(mapper.getNotifyUsers(7L)).thenReturn(users);

    SpaceUsageStatJob job = new SpaceUsageStatJob();
    ReflectionTestUtils.setField(job, "spaceUsageStatMapper", mapper);
    ReflectionTestUtils.setField(job, "systemConfigRepository", configRepository);
    ReflectionTestUtils.setField(job, "spaceQuotaNotifier", notifier);

    job.doExecute(null, new BatchJobParam());

    verify(mapper).refreshSpaceUsage();
    verify(mapper).getQuotaWarnings(90, 1024L);
    verify(mapper).getNotifyUsers(7L);
    verify(notifier).notifySpace(warning, users, 90);
  }

  @Test
  void doExecute_withoutWarnings_skipsNotify() throws Exception {
    SpaceUsageStatMapper mapper = mock(SpaceUsageStatMapper.class);
    SystemConfigRepository configRepository = mock(SystemConfigRepository.class);
    SpaceQuotaNotifier notifier = mock(SpaceQuotaNotifier.class);
    when(mapper.refreshSpaceUsage()).thenReturn(1);
    when(configRepository.getValue(SystemConfigKey.SPACE_QUOTA_WARN_PERCENT.getKey(), 90))
        .thenReturn(90);
    when(configRepository.getValue(SystemConfigKey.SPACE_DEFAULT_QUOTA_BYTES.getKey(), DEFAULT_QUOTA))
        .thenReturn(DEFAULT_QUOTA);
    when(mapper.getQuotaWarnings(90, DEFAULT_QUOTA)).thenReturn(List.of());

    SpaceUsageStatJob job = new SpaceUsageStatJob();
    ReflectionTestUtils.setField(job, "spaceUsageStatMapper", mapper);
    ReflectionTestUtils.setField(job, "systemConfigRepository", configRepository);
    ReflectionTestUtils.setField(job, "spaceQuotaNotifier", notifier);

    job.doExecute(null, new BatchJobParam());

    verify(notifier, never()).notifySpace(any(), any(), anyInt());
  }
}
