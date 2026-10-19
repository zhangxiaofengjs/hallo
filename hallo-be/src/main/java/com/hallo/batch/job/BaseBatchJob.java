package com.hallo.batch.job;

import java.time.Duration;
import java.time.LocalDateTime;

import org.quartz.DisallowConcurrentExecution;
import org.quartz.Job;
import org.quartz.JobDataMap;
import org.quartz.JobExecutionContext;
import org.quartz.JobExecutionException;
import org.quartz.JobKey;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;

import com.hallo.batch.enums.ExecutionStatus;
import com.hallo.batch.event.BatchJobCompletedEvent;
import com.hallo.batch.mapper.model.BatchJobExecutionLogModel;
import com.hallo.batch.repository.BatchJobExecutionLogRepository;

/**
 * 批处理作业抽象基类，所有批处理作业必须继承此类。
 * 自动处理：执行日志记录、异常捕获、完成事件发布。
 * {@link DisallowConcurrentExecution} 保证同一 JobKey 不会并发执行。
 *
 * @author zhangxiaofeng
 * @create 2026年10月15日
 */
@DisallowConcurrentExecution
public abstract class BaseBatchJob<T extends BatchJobParam> implements Job {

  protected final Logger log = LoggerFactory.getLogger(getClass());

  /** 定义ID在JobDataMap中的key */
  public static final String KEY_DEFINITION_ID = "definitionId";
  public static final String KEY_PARAM = "JOB_PARAM";

  /** SCHEDULER触发 */
  public static final String TRIGGERED_BY_SCHEDULER = "SCHEDULER";

  /** MANUAL触发 */
  public static final String TRIGGERED_BY_MANUAL = "MANUAL";

  @Autowired
  private ApplicationEventPublisher eventPublisher;

  @Autowired
  private BatchJobExecutionLogRepository batchJobExecutionLogRepository;

  @Override
  public final void execute(JobExecutionContext context) throws JobExecutionException {
    JobKey jobKey = context.getJobDetail().getKey();
    JobDataMap dataMap = context.getMergedJobDataMap();

    T param = (T) dataMap.get(KEY_PARAM);
    // 定时触发的作业没有手动参数，读取时可能为 null
    if (param == null) {
      param = (T) new BatchJobParam();
    }

    // 定义ID：只有按定义表注册的作业才有这个 key；动态注册的（如用户定时任务）没有。
    // Quartz 的 getLong 碰到缺失的 key 会抛 ClassCastException，所以按对象读、缺失就是 null
    Object definitionIdValue = dataMap.get(KEY_DEFINITION_ID);
    Long definitionId = definitionIdValue instanceof Number number ? number.longValue() : null;
    String triggeredBy = param.isManual() ? TRIGGERED_BY_MANUAL : TRIGGERED_BY_SCHEDULER;

    LocalDateTime startTime = LocalDateTime.now();
    String jobName = jobKey.getName();
    String jobGroup = jobKey.getGroup();

    log.info("批处理作业开始执行: jobName={}, jobGroup={}, triggeredBy={}", jobName, jobGroup, triggeredBy);

    // 创建执行日志（状态=RUNNING）
    BatchJobExecutionLogModel executionLog = new BatchJobExecutionLogModel();
    executionLog.setDefinitionId(definitionId != null && definitionId > 0 ? definitionId : null);
    executionLog.setJobName(jobName);
    executionLog.setJobGroup(jobGroup);
    executionLog.setStartTime(startTime);
    executionLog.setStatus(ExecutionStatus.RUNNING.name());
    executionLog.setTriggeredBy(triggeredBy);
    executionLog.setCreatedUserId(0L);
    executionLog.setUpdatedUserId(0L);
    batchJobExecutionLogRepository.add(executionLog);

    try {
      doExecute(context, param);

      LocalDateTime endTime = LocalDateTime.now();
      long durationMs = Duration.between(startTime, endTime).toMillis();

      // 更新执行日志为SUCCESS
      executionLog.setEndTime(endTime);
      executionLog.setDurationMs(durationMs);
      executionLog.setStatus(ExecutionStatus.SUCCESS.name());
      executionLog.setResultMessage("执行成功");
      batchJobExecutionLogRepository.update(executionLog);

      log.info("批处理作业执行成功: jobName={}, jobGroup={}, durationMs={}", jobName, jobGroup, durationMs);

      // 发布完成事件
      publishCompletedEvent(definitionId, jobName, jobGroup, executionLog, triggeredBy, startTime, endTime);

    } catch (Exception e) {
      LocalDateTime endTime = LocalDateTime.now();
      long durationMs = Duration.between(startTime, endTime).toMillis();

      // 更新执行日志为FAILED
      executionLog.setEndTime(endTime);
      executionLog.setDurationMs(durationMs);
      executionLog.setStatus(ExecutionStatus.FAILED.name());
      executionLog.setErrorMessage(e.getMessage());
      batchJobExecutionLogRepository.update(executionLog);

      log.error("批处理作业执行失败: jobName={}, jobGroup={}, durationMs={}", jobName, jobGroup, durationMs, e);

      // 发布完成事件（携带失败信息）
      publishCompletedEvent(definitionId, jobName, jobGroup, executionLog, triggeredBy, startTime, endTime);

      throw new JobExecutionException(e);
    }
  }

  /**
   * 具体的作业逻辑，子类必须实现
   *
   * @param context Quartz 作业执行上下文
   * @param param   作业参数
   * @throws Exception 执行失败时抛出异常
   */
  protected abstract void doExecute(JobExecutionContext context, T param) throws Exception;

  private void publishCompletedEvent(Long definitionId, String jobName, String jobGroup,
      BatchJobExecutionLogModel executionLog, String triggeredBy,
      LocalDateTime startTime, LocalDateTime endTime) {
    try {
      BatchJobCompletedEvent event = new BatchJobCompletedEvent(
          definitionId, jobName, jobGroup, executionLog.getId(), executionLog.getStatus(),
          executionLog.getResultMessage(), executionLog.getErrorMessage(), executionLog.getDurationMs(),
          startTime, endTime, triggeredBy);
      eventPublisher.publishEvent(event);
    } catch (Exception e) {
      log.warn("发布批处理作业完成事件失败: jobName={}", jobName, e);
    }
  }
}
