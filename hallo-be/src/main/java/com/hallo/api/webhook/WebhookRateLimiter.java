package com.hallo.api.webhook;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;

import org.springframework.stereotype.Component;

import com.hallo.fw.config.WebhookConfig;

/**
 * webhook 接收频次限流器：按令牌（tokenId）固定窗口计数，超限拒绝
 *
 * <p>
 * 单实例内存实现：窗口按 epoch 对齐，窗口翻转自动重置计数。
 * 活跃令牌数很少，map 极小；仅当 size 超阈值时惰性清扫陈旧窗口条目，防止长期运行后无限增长。
 *
 * @author zhangxiaofeng
 */
@Component
public class WebhookRateLimiter {

  /** 超过该数量才触发惰性清扫，防止 map 无限增长 */
  private static final int SWEEP_THRESHOLD = 10_000;

  private final long windowSeconds;
  private final int maxRequests;

  /** tokenId → 当前窗口计数器 */
  private final ConcurrentHashMap<Long, WindowCounter> counters = new ConcurrentHashMap<>();

  public WebhookRateLimiter(WebhookConfig webhookConfig) {
    this.windowSeconds = webhookConfig.getRateLimitWindowSeconds();
    this.maxRequests = webhookConfig.getRateLimitMaxRequests();
  }

  /**
   * 尝试放行：未超限返回 true 并计数，超限返回 false
   */
  public boolean tryAcquire(Long tokenId) {
    long windowStart = nowWindowStart();
    AtomicReference<Boolean> allowed = new AtomicReference<>(false);
    // compute 在桶锁内完成「读→判→写」，原子并发安全
    counters.compute(tokenId, (key, counter) -> {
      if (counter == null || counter.windowStart != windowStart) {
        counter = new WindowCounter(windowStart, 0); // 窗口翻转 → 重置
      }
      if (counter.count < maxRequests) {
        counter.count++;
        allowed.set(true);
      }
      return counter;
    });
    if (counters.size() > SWEEP_THRESHOLD) {
      sweepStale();
    }
    return allowed.get();
  }

  /** 当前窗口起始时间戳（epoch 对齐） */
  private long nowWindowStart() {
    return System.currentTimeMillis() / (windowSeconds * 1000) * (windowSeconds * 1000);
  }

  /** 清扫已过期窗口的条目（仅防无限增长；正常情况 map 很小） */
  private void sweepStale() {
    long windowStart = nowWindowStart();
    counters.entrySet().removeIf(entry -> entry.getValue().windowStart != windowStart);
  }

  /** 单令牌当前窗口计数器（仅经 compute 访问，桶锁保证可见性） */
  private static class WindowCounter {
    final long windowStart;
    int count;

    WindowCounter(long windowStart, int count) {
      this.windowStart = windowStart;
      this.count = count;
    }
  }
}
