package com.hallo.batch.listener;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import com.hallo.batch.event.BatchJobCompletedEvent;

/**
 * 批处理作业通知监听器
 * 监听 BatchJobCompletedEvent 事件，根据通知配置执行通知动作
 * 当前默认使用 LOG 渠道记录结果，后续可扩展 EMAIL / WEBHOOK 等渠道
 *
 * @author zhangxiaofeng
 * @create 2026年10月15日
 */
@Component
public class BatchNotificationListener {

  private static final Logger log = LoggerFactory.getLogger(BatchNotificationListener.class);

  /**
   * 处理批处理作业完成事件
   */
  @EventListener
  public void handleBatchJobCompleted(BatchJobCompletedEvent event) {
    String status = event.getStatus();
    if ("SUCCESS".equals(status)) {
      log.info("[批处理通知] 作业执行成功 - 作业: {}, 分组: {}, 耗时: {}ms, 结果: {}",
              event.getJobName(), event.getJobGroup(), event.getDurationMs(), event.getResultMessage());
    } else {
      log.error("[批处理通知] 作业执行失败 - 作业: {}, 分组: {}, 耗时: {}ms, 错误: {}",
              event.getJobName(), event.getJobGroup(), event.getDurationMs(), event.getErrorMessage());
    }
  }
}
