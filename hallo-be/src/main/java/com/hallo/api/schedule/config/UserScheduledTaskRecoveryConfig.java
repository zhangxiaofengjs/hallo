package com.hallo.api.schedule.config;

import java.util.List;

import org.quartz.JobDataMap;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import com.hallo.api.common.HalloConstants;
import com.hallo.api.schedule.job.UserScheduledTaskDispatchJob;
import com.hallo.api.schedule.mapper.model.UserScheduledTaskModel;
import com.hallo.api.schedule.mapper.parameter.UserScheduledTaskParam;
import com.hallo.api.schedule.repository.UserScheduledTaskRepository;
import com.hallo.batch.scheduler.BatchSchedulerManager;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 应用启动时把用户定时任务动态注册到内存调度器。
 *
 * <p>用户任务不写入作业定义表 t_batch_job_definitions，直接以
 * {@code USER_TASK_<任务ID>} / 分组 {@code USER_TASK} 注册到 Quartz。
 *
 * @author zhangxiaofeng
 * @create 2026年10月16日
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class UserScheduledTaskRecoveryConfig {

  /** 任务状态：可执行 */
  private static final String STATUS_ACTIVE = "ACTIVE";

  private final BatchSchedulerManager schedulerManager;
  private final UserScheduledTaskRepository userScheduledTaskRepository;

  @EventListener(ApplicationReadyEvent.class)
  public void onApplicationReady() {
    log.info("开始恢复用户定时任务到内存调度器...");
    List<UserScheduledTaskModel> tasks =
        userScheduledTaskRepository.getList(new UserScheduledTaskParam().setStatus(STATUS_ACTIVE));

    int registered = 0;
    for (UserScheduledTaskModel task : tasks) {
      try {
        schedulerManager.registerByCron(jobName(task.getId()), HalloConstants.USER_TASK_JOB_GROUP,
            UserScheduledTaskDispatchJob.class, task.getCronExpression(), buildJobDataMap(task));
        registered++;
      } catch (Exception e) {
        // 单条用户数据异常不阻断系统启动
        log.error("注册用户定时任务失败，已跳过: taskId={}, cron={}", task.getId(), task.getCronExpression(), e);
      }
    }

    log.info("用户定时任务恢复完成: 活跃={}", registered);
  }

  /** 构建作业名：USER_TASK_<任务ID> */
  public static String jobName(Long taskId) {
    return HalloConstants.USER_TASK_JOB_NAME_PREFIX + taskId;
  }

  /** 构建作业数据：只带任务ID，作业执行时按ID回查最新任务内容 */
  private static JobDataMap buildJobDataMap(UserScheduledTaskModel task) {
    JobDataMap dataMap = new JobDataMap();
    dataMap.put(UserScheduledTaskDispatchJob.KEY_TASK_ID, task.getId());
    return dataMap;
  }
}
