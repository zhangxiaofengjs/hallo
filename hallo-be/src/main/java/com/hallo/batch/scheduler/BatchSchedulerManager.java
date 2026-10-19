package com.hallo.batch.scheduler;

import java.text.ParseException;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Set;
import java.util.TimeZone;

import org.quartz.CronExpression;
import org.quartz.CronScheduleBuilder;
import org.quartz.CronTrigger;
import org.quartz.JobBuilder;
import org.quartz.JobDataMap;
import org.quartz.JobDetail;
import org.quartz.JobKey;
import org.quartz.Scheduler;
import org.quartz.SchedulerException;
import org.quartz.Trigger;
import org.quartz.TriggerBuilder;
import org.quartz.TriggerKey;
import org.quartz.impl.matchers.GroupMatcher;
import org.springframework.stereotype.Component;

import com.hallo.batch.job.BaseBatchJob;
import com.hallo.batch.job.BatchJobParam;
import com.hallo.batch.mapper.model.BatchJobDefinitionModel;
import com.hallo.batch.mapper.parameter.BatchJobDefinitionParam;
import com.hallo.batch.repository.BatchJobDefinitionRepository;
import com.hallo.fw.exception.BizException;

import lombok.extern.slf4j.Slf4j;

/**
 * Quartz 调度器管理 — 封装所有与 Quartz API 的直接交互
 *
 * @author zhangxiaofeng
 * @create 2026年10月15日
 */
@Slf4j
@Component
public class BatchSchedulerManager {

  private final Scheduler scheduler;
  private final BatchJobDefinitionRepository batchJobDefinitionRepository;

  public BatchSchedulerManager(Scheduler scheduler, BatchJobDefinitionRepository batchJobDefinitionRepository) {
    this.scheduler = scheduler;
    this.batchJobDefinitionRepository = batchJobDefinitionRepository;
  }

  // ==================== Key 构建（静态工具方法） ====================

  private static JobKey jobKey(BatchJobDefinitionModel def) {
    return new JobKey(def.getJobName(), def.getJobGroup());
  }

  private static TriggerKey triggerKey(BatchJobDefinitionModel def) {
    return new TriggerKey(def.getJobName(), def.getJobGroup());
  }

  public static boolean hasCron(BatchJobDefinitionModel def) {
    return def.getCronExpression() != null && !def.getCronExpression().isEmpty();
  }

  /**
   * 校验 Cron 表达式是否合法，非法时抛出异常
   */
  public void validateCron(String cronExpression) {
    CronScheduleBuilder.cronSchedule(cronExpression);
  }

  // ==================== 注册 ====================

  /**
   * 向 Quartz 注册作业。有 Cron 表达式则关联触发器，无则仅存储为可手动触发的持久作业。
   */
  public void register(BatchJobDefinitionModel def) throws Exception {
    Class<? extends BaseBatchJob<?>> jobClass = loadJobClass(def.getJobClass());

    JobDetail jobDetail = JobBuilder.newJob(jobClass)
        .withIdentity(def.getJobName(), def.getJobGroup())
        .withDescription(def.getDescription())
        .usingJobData(buildJobDataMap(def))
        .storeDurably(true)
        .build();

    if (hasCron(def)) {
      scheduler.scheduleJob(jobDetail,
          buildCronTrigger(def.getJobName(), def.getJobGroup(), def.getCronExpression(), null));
    } else {
      scheduler.addJob(jobDetail, true);
    }
  }

  /**
   * 按 Cron 表达式动态注册作业（不走定义表，如用户定时任务）。
   * 同名作业已存在时先删除再注册，保证以调用方数据为准。
   *
   * @param jobName        作业名称
   * @param jobGroup       作业分组
   * @param jobClass       作业类
   * @param cronExpression Cron 表达式
   * @param dataMap        作业数据
   * @param timeZone       触发时区（IANA）；空则用服务器默认时区
   */
  public void registerByCron(String jobName, String jobGroup, Class<? extends BaseBatchJob<?>> jobClass,
      String cronExpression, JobDataMap dataMap, String timeZone) throws SchedulerException {
    JobKey key = new JobKey(jobName, jobGroup);
    if (scheduler.checkExists(key)) {
      scheduler.deleteJob(key);
    }
    JobDetail jobDetail = JobBuilder.newJob(jobClass)
        .withIdentity(jobName, jobGroup)
        .usingJobData(dataMap)
        .storeDurably(true)
        .build();
    scheduler.scheduleJob(jobDetail, buildCronTrigger(jobName, jobGroup, cronExpression, timeZone));
  }

  // ==================== 触发器操作 ====================

  /**
   * 手动触发作业执行（通过作业名称和参数）
   */
  public <T extends BatchJobParam> void triggerJob(String jobName, T jobParam) {
    BatchJobDefinitionParam param = new BatchJobDefinitionParam();
    param.setJobName(jobName);
    List<BatchJobDefinitionModel> definitions = batchJobDefinitionRepository.getList(param);
    if (definitions.isEmpty()) {
      throw new BizException("批处理作业 " + jobName + " 不存在");
    }
    BatchJobDefinitionModel definition = definitions.get(0);

    JobDataMap dataMap = buildJobDataMap(definition);
    if (jobParam != null) {
      dataMap.put(BaseBatchJob.KEY_PARAM, jobParam);
    }
    try {
      triggerJob(definition, dataMap);
    } catch (SchedulerException e) {
      log.error("触发批处理作业失败: jobName={}", jobName, e);
      throw new BizException("批处理作业启动失败: " + e.getMessage());
    }
  }

  /**
   * 手动触发作业执行（通过定义模型）
   */
  public void triggerJob(BatchJobDefinitionModel def, JobDataMap dataMap) throws SchedulerException {
    scheduler.triggerJob(jobKey(def), dataMap);
  }

  /**
   * 暂停触发器
   */
  public void pauseTrigger(BatchJobDefinitionModel def) throws SchedulerException {
    scheduler.pauseTrigger(triggerKey(def));
  }

  /**
   * 恢复触发器
   */
  public void resumeTrigger(BatchJobDefinitionModel def) throws SchedulerException {
    scheduler.resumeTrigger(triggerKey(def));
  }

  // ==================== 作业操作 ====================

  /**
   * 检查作业是否已在调度器中
   */
  public boolean checkExists(BatchJobDefinitionModel def) throws SchedulerException {
    return scheduler.checkExists(jobKey(def));
  }

  /**
   * 获取作业当前关联的触发器数量
   */
  public int getTriggerCount(BatchJobDefinitionModel def) throws SchedulerException {
    return scheduler.getTriggersOfJob(jobKey(def)).size();
  }

  /**
   * 从调度器中删除作业
   */
  public void deleteJob(BatchJobDefinitionModel def) throws SchedulerException {
    scheduler.deleteJob(jobKey(def));
  }

  /**
   * 从调度器中删除作业（通过 jobName + jobGroup）
   */
  public void deleteJob(String jobName, String jobGroup) throws SchedulerException {
    scheduler.deleteJob(new JobKey(jobName, jobGroup));
  }

  /**
   * 手动触发已注册的作业（通过 jobName + jobGroup），用于后台任务管理
   */
  public void triggerRegisteredJob(String jobName, String jobGroup) throws SchedulerException {
    scheduler.triggerJob(new JobKey(jobName, jobGroup));
  }

  /**
   * 暂停指定作业的触发器（通过 jobName + jobGroup），用于后台任务管理
   */
  public void pauseTrigger(String jobName, String jobGroup) throws SchedulerException {
    scheduler.pauseTrigger(new TriggerKey(jobName, jobGroup));
  }

  /**
   * 恢复指定作业的触发器（通过 jobName + jobGroup），用于后台任务管理
   */
  public void resumeTrigger(String jobName, String jobGroup) throws SchedulerException {
    scheduler.resumeTrigger(new TriggerKey(jobName, jobGroup));
  }

  /**
   * 枚举当前调度器中已注册的全部作业（含定义表和动态加入的任务）
   */
  public List<RegisteredJobInfo> listRegisteredJobs() throws SchedulerException {
    Set<JobKey> jobKeys = scheduler.getJobKeys(GroupMatcher.anyGroup());
    List<RegisteredJobInfo> result = new ArrayList<>(jobKeys.size());
    for (JobKey key : jobKeys) {
      JobDetail detail = scheduler.getJobDetail(key);
      RegisteredJobInfo info = new RegisteredJobInfo();
      info.setJobName(key.getName());
      info.setJobGroup(key.getGroup());
      if (detail != null) {
        info.setJobClass(detail.getJobClass().getName());
        info.setDescription(detail.getDescription());
      }
      enrichTriggerInfo(key, info);
      result.add(info);
    }
    return result;
  }

  /**
   * 补充单作业的触发器信息（Cron 表达式、下一次执行时间、暂停状态）
   */
  private void enrichTriggerInfo(JobKey key, RegisteredJobInfo info) throws SchedulerException {
    List<? extends Trigger> triggers = scheduler.getTriggersOfJob(key);
    if (triggers.isEmpty()) {
      info.setNextFireTime(null);
      info.setPaused(false);
      return;
    }
    Trigger trigger = triggers.get(0);
    if (trigger instanceof CronTrigger cronTrigger) {
      info.setCronExpression(cronTrigger.getCronExpression());
    }
    Date nextFireTime = trigger.getNextFireTime();
    info.setNextFireTime(toLocalDateTime(nextFireTime, null));
    info.setPaused(scheduler.getTriggerState(trigger.getKey()) == Trigger.TriggerState.PAUSED);
  }

  /**
   * 取作业的下一次触发时间（epoch 毫秒）；未注册、无触发器或无后续触发时返回 null
   */
  public Long getNextFireTimeMillis(String jobName, String jobGroup) throws SchedulerException {
    List<? extends Trigger> triggers = scheduler.getTriggersOfJob(new JobKey(jobName, jobGroup));
    if (triggers.isEmpty()) {
      return null;
    }
    Date next = triggers.get(0).getNextFireTime();
    return next == null ? null : next.getTime();
  }

  /**
   * 计算 Cron 表达式接下来的触发时间，用于界面预览；表达式非法时抛 IllegalArgumentException。
   *
   * @param timeZone 触发时区（IANA）；空则用服务器默认时区，与触发器注册保持同一口径
   */
  public List<LocalDateTime> nextFireTimes(String cronExpression, int count, String timeZone) {
    CronExpression expression;
    try {
      expression = new CronExpression(cronExpression);
    } catch (ParseException e) {
      throw new IllegalArgumentException("Cron 表达式不合法: " + cronExpression, e);
    }
    expression.setTimeZone(zoneOf(timeZone));

    List<LocalDateTime> times = new ArrayList<>(count);
    Date next = expression.getNextValidTimeAfter(new Date());
    while (next != null && times.size() < count) {
      times.add(toLocalDateTime(next, timeZone));
      next = expression.getNextValidTimeAfter(next);
    }
    return times;
  }

  // ==================== 内部辅助 ====================

  /**
   * 构建 JobDataMap
   */
  public JobDataMap buildJobDataMap(BatchJobDefinitionModel def) {
    JobDataMap map = new JobDataMap();
    map.put(BaseBatchJob.KEY_DEFINITION_ID, def.getId());
    return map;
  }

  /**
   * 构建 Cron 触发器；timeZone 为空时用服务器默认时区
   */
  private static Trigger buildCronTrigger(String jobName, String jobGroup, String cronExpression,
      String timeZone) {
    return TriggerBuilder.newTrigger()
        .withIdentity(jobName, jobGroup)
        .withSchedule(CronScheduleBuilder.cronSchedule(cronExpression).inTimeZone(zoneOf(timeZone)))
        .build();
  }

  /** IANA 时区 id → TimeZone；空则服务器默认 */
  private static TimeZone zoneOf(String timeZone) {
    return timeZone == null || timeZone.isBlank()
        ? TimeZone.getDefault()
        : TimeZone.getTimeZone(ZoneId.of(timeZone));
  }

  /** Date → 指定时区的 LocalDateTime；入参为空时返回 null */
  private static LocalDateTime toLocalDateTime(Date date, String timeZone) {
    return date == null ? null
        : LocalDateTime.ofInstant(Instant.ofEpochMilli(date.getTime()), zoneOf(timeZone).toZoneId());
  }

  private Class<? extends BaseBatchJob<?>> loadJobClass(String className) {
    try {
      return (Class<? extends BaseBatchJob<?>>) Class.forName(className)
          .asSubclass(BaseBatchJob.class);
    } catch (ClassNotFoundException e) {
      throw new IllegalArgumentException("作业类不存在: " + className, e);
    } catch (ClassCastException e) {
      throw new IllegalArgumentException("作业类必须继承 BaseBatchJob: " + className, e);
    }
  }
}
