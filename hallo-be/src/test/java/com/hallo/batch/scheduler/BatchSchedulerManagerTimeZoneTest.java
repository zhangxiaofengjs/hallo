package com.hallo.batch.scheduler;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.quartz.Scheduler;

import com.hallo.batch.repository.BatchJobDefinitionRepository;

/**
 * Cron 预览按指定时区解释：同一条表达式在不同时区对应不同瞬间。
 */
class BatchSchedulerManagerTimeZoneTest {

  private final BatchSchedulerManager manager = new BatchSchedulerManager(mock(Scheduler.class),
      mock(BatchJobDefinitionRepository.class));

  @Test
  void nextFireTimes_usesGivenZone() {
    List<LocalDateTime> tokyo = manager.nextFireTimes("0 0 9 * * ?", 1, "Asia/Tokyo");
    List<LocalDateTime> shanghai = manager.nextFireTimes("0 0 9 * * ?", 1, "Asia/Shanghai");

    // 两边都是当地的 09:00
    assertEquals(9, tokyo.get(0).getHour());
    assertEquals(0, tokyo.get(0).getMinute());
    assertEquals(9, shanghai.get(0).getHour());

    // 同一瞬间：上海 09:00 = 东京 10:00，所以上海那条规则的触发瞬间比东京那条晚 1 小时
    assertEquals(tokyo.get(0).plusHours(1),
        shanghai.get(0).atZone(ZoneId.of("Asia/Shanghai"))
            .withZoneSameInstant(ZoneId.of("Asia/Tokyo")).toLocalDateTime());
  }

  @Test
  void nextFireTimes_oneShotWithYear_usesGivenZone() {
    List<LocalDateTime> times = manager.nextFireTimes("0 30 9 21 10 ? 2027", 1, "Asia/Tokyo");

    assertEquals(LocalDateTime.of(2027, 10, 21, 9, 30), times.get(0));
  }
}
