package com.hallo.fw.config;

import java.util.concurrent.Executor;
import java.util.concurrent.ThreadPoolExecutor;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

/**
 * 应用级异步配置：全局唯一 @EnableAsync + 各异步线程池 bean
 *
 * <p>
 * webhookExecutor：webhook 异步分发线程池。拒绝策略用 {@code CallerRunsPolicy}：
 * 队列满时任务回退到提交线程执行，避免 {@code TaskRejectedException} 同步抛给控制器——
 * 事件已入库提交（RECEIVED），若被拒，发送方拿 500 会重试，但去重返回 null 后不再触发分发，事件将永久滞留。
 *
 * @author zhangxiaofeng
 */
@Configuration
@EnableAsync
public class AsyncConfig {

  private final WebhookConfig webhookConfig;

  public AsyncConfig(WebhookConfig webhookConfig) {
    this.webhookConfig = webhookConfig;
  }

  @Bean("webhookExecutor")
  public Executor webhookExecutor() {
    ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
    executor.setCorePoolSize(webhookConfig.getThreadPoolCoreSize());
    executor.setMaxPoolSize(webhookConfig.getThreadPoolMaxSize());
    executor.setQueueCapacity(webhookConfig.getThreadPoolQueueCapacity());
    executor.setThreadNamePrefix("webhook-");
    // 队列满时不拒绝：回退到提交线程执行，保证已入库事件必被分发（见类 JavaDoc）
    executor.setRejectedExecutionHandler(new ThreadPoolExecutor.CallerRunsPolicy());
    executor.initialize();
    return executor;
  }

  @Bean("aiExecutor")
  public Executor aiExecutor() {
    ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
    executor.setCorePoolSize(1);
    executor.setMaxPoolSize(2);
    executor.setQueueCapacity(16);
    executor.setThreadNamePrefix("ai-");
    // 队列满时不拒绝：回退到提交线程执行，避免 AI 机器人回复任务丢失
    executor.setRejectedExecutionHandler(new ThreadPoolExecutor.CallerRunsPolicy());
    executor.initialize();
    return executor;
  }
}
