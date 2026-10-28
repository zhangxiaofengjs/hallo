package com.hallo.fw.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;

/**
 * 调度器配置：供动态一次性任务使用（如语音通话超时结算）
 *
 * @author zhangxiaofeng
 * @create 2026年08月21日
 */
@Configuration
public class SchedulerConfig {

  @Bean
  public ThreadPoolTaskScheduler voiceCallTaskScheduler() {
    ThreadPoolTaskScheduler scheduler = new ThreadPoolTaskScheduler();
    scheduler.setPoolSize(1);
    scheduler.setThreadNamePrefix("voice-call-sched-");
    return scheduler;
  }

  @Bean
  public ThreadPoolTaskScheduler screenshareTaskScheduler() {
    ThreadPoolTaskScheduler scheduler = new ThreadPoolTaskScheduler();
    scheduler.setPoolSize(1);
    scheduler.setThreadNamePrefix("screenshare-sched-");
    return scheduler;
  }

  @Bean
  public ThreadPoolTaskScheduler groupCheckinTaskScheduler() {
    ThreadPoolTaskScheduler scheduler = new ThreadPoolTaskScheduler();
    scheduler.setPoolSize(1);
    scheduler.setThreadNamePrefix("group-checkin-sched-");
    return scheduler;
  }

  @Bean
  public ThreadPoolTaskScheduler webSocketHeartbeatTaskScheduler() {
    ThreadPoolTaskScheduler scheduler = new ThreadPoolTaskScheduler();
    scheduler.setPoolSize(1);
    scheduler.setThreadNamePrefix("ws-heartbeat-");
    scheduler.setRemoveOnCancelPolicy(true);
    return scheduler;
  }
}
