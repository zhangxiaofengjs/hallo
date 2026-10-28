package com.hallo.api.schedule.service;

import org.quartz.JobDataMap;
import org.quartz.SchedulerException;
import org.springframework.stereotype.Component;

import com.hallo.api.common.constants.HalloConstants;
import com.hallo.api.schedule.job.UserScheduledTaskDispatchJob;
import com.hallo.api.schedule.job.UserScheduledTaskDispatchJobParam;
import com.hallo.api.schedule.mapper.model.UserScheduledTaskModel;
import com.hallo.batch.job.BaseBatchJob;
import com.hallo.batch.scheduler.BatchSchedulerManager;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 用户定时任务 ↔ Quartz 作业的映射与调度器操作。
 *
 * <p>
 * 用户任务不写入作业定义表，直接以 {@code USER_TASK_<任务ID>} / 分组 {@code USER_TASK}
 * 动态注册；作业名与作业数据的规则只在这里定义，注册、摘除、查询都走这里。
 *
 * @author zhangxiaofeng
 * @create 2026年10月16日
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class UserScheduledTaskScheduler {

  private final BatchSchedulerManager schedulerManager;

  /** 作业名：USER_TASK_<任务ID> */
  public String jobName(Long taskId) {
    return HalloConstants.USER_TASK_JOB_NAME_PREFIX + taskId;
  }

  /**
   * 按任务当前内容注册到调度器；同名作业已存在时以本次内容为准（重注册）。
   *
   * <p>
   * 作业数据里除任务ID外只带任务所在空间ID：作业线程没有请求上下文，派发作业拿它回放
   * {@code SpaceContext}（空间 uid 由作业按 ID 现查，可变信息不进触发器）。
   */
  public void register(UserScheduledTaskModel task) throws SchedulerException {
    Long spaceId = task.getSpaceId();
    if (spaceId == null) {
      // 空间ID 由仓储层在入库/查询时落在行上；拿不到说明调用方给的是没落库的对象
      throw new SchedulerException("用户定时任务缺少空间ID，无法注册: taskId=" + task.getId());
    }
    // 任务ID与空间ID 走作业参数（KEY_PARAM），执行时按类型直接取；作业里再按空间ID 回查最新内容
    JobDataMap dataMap = new JobDataMap();
    dataMap.put(BaseBatchJob.KEY_PARAM,
        new UserScheduledTaskDispatchJobParam().setTaskId(task.getId()).setSpaceId(spaceId));
    schedulerManager.registerByCron(jobName(task.getId()), HalloConstants.USER_TASK_JOB_GROUP,
        UserScheduledTaskDispatchJob.class, task.getCronExpression(), dataMap, task.getTimeZone());
  }

  /** 从调度器摘除任务 */
  public void unregister(Long taskId) throws SchedulerException {
    schedulerManager.deleteJob(jobName(taskId), HalloConstants.USER_TASK_JOB_GROUP);
  }

  /** 取任务的下一次触发时间（epoch 毫秒）；未注册或查询失败返回 null（只读操作不向上抛） */
  public Long getNextFireTimeMillis(Long taskId) {
    try {
      return schedulerManager.getNextFireTimeMillis(jobName(taskId), HalloConstants.USER_TASK_JOB_GROUP);
    } catch (SchedulerException e) {
      log.warn("取用户定时任务下次触发时间失败: taskId={}", taskId, e);
      return null;
    }
  }

  /**
   * Cron 是否还有下一次触发时间（按任务时区计算）。
   *
   * <p>
   * 一次性任务执行完后 Cron 不再有后续时刻，调用方据此把任务标记为已失效。
   */
  public boolean hasNextFireTime(UserScheduledTaskModel task) {
    return !schedulerManager
        .nextFireTimes(task.getCronExpression(), 1, task.getTimeZone()).isEmpty();
  }
}
