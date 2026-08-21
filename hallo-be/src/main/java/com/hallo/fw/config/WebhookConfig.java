package com.hallo.fw.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import lombok.Data;

/**
 * webhook 模块配置（application.yml: hallo.webhook.*）
 *
 * @author zhangxiaofeng
 */
@Data
@Component
@ConfigurationProperties(prefix = "hallo.webhook")
public class WebhookConfig {

  /** 接收接口令牌请求头名称 */
  private String tokenHeader = "X-Hallo-Webhook-Token";

  /** 限流窗口（秒） */
  private long rateLimitWindowSeconds = 60;

  /** 窗口内最大请求数 */
  private int rateLimitMaxRequests = 100;

  /** webhook 异步分发线程池核心线程数 */
  private int threadPoolCoreSize = 2;

  /** webhook 异步分发线程池最大线程数 */
  private int threadPoolMaxSize = 4;

  /** webhook 异步分发线程池队列容量 */
  private int threadPoolQueueCapacity = 500;
}