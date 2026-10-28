package com.hallo.api.schedule.job;

import java.util.List;

import org.quartz.JobExecutionContext;
import org.quartz.SchedulerException;
import org.springframework.beans.factory.annotation.Autowired;

import com.hallo.api.common.enums.UserScheduledTaskStatus;
import com.hallo.api.schedule.mapper.model.UserScheduledTaskModel;
import com.hallo.api.schedule.mapper.parameter.UserScheduledTaskParam;
import com.hallo.api.schedule.notify.UserScheduledTaskNotifier;
import com.hallo.api.schedule.repository.UserScheduledTaskRepository;
import com.hallo.api.schedule.service.UserScheduledTaskScheduler;
import com.hallo.api.shared.mapper.model.SpaceRepositoryModel;
import com.hallo.api.shared.repository.SpaceRepository;
import com.hallo.batch.job.BaseBatchJob;
import com.hallo.fw.context.SpaceContext;
import com.hallo.fw.context.SpaceScope;

/**
 * 用户定时任务派发作业：到点后以机器人身份把提醒发到任务的目标会话（私聊归属用户 / 群聊）。
 *
 * <p>
 * 提醒消息发在任务创建时所处的空间：注册触发器时把空间ID记进作业数据，执行时按 ID 查空间、
 * 回放 {@code SpaceContext} 后再读写与推送。
 *
 * @author zhangxiaofeng
 * @create 2026年10月16日
 */
public class UserScheduledTaskDispatchJob extends BaseBatchJob<UserScheduledTaskDispatchJobParam> {

  @Autowired
  private UserScheduledTaskRepository userScheduledTaskRepository;

  @Autowired
  private SpaceRepository spaceRepository;

  @Autowired
  private UserScheduledTaskNotifier userScheduledTaskNotifier;

  @Autowired
  private UserScheduledTaskScheduler userScheduledTaskScheduler;

  @Override
  protected void doExecute(JobExecutionContext context, UserScheduledTaskDispatchJobParam param) {
    String jobName = context.getJobDetail().getKey().getName();
    // 任务ID与空间ID 都随作业参数进来（KEY_PARAM），不用翻 JobDataMap
    Long taskId = param.getTaskId();
    if (taskId == null || taskId <= 0) {
      log.warn("用户定时任务缺少任务ID，跳过执行: jobName={}", jobName);
      return;
    }
    Long spaceId = param.getSpaceId();
    if (spaceId == null || spaceId <= 0) {
      log.warn("用户定时任务缺少空间信息，跳过执行: jobName={}, taskId={}", jobName, taskId);
      return;
    }
    // 空间 uid 不存进作业数据（可变信息不进触发器），按空间ID 现查；空间没了这条提醒就无处可发
    SpaceRepositoryModel space = spaceRepository.getSpace(spaceId);
    if (space == null || space.getUid() == null || space.getUid().isBlank()) {
      log.warn("用户定时任务所属空间不存在，跳过执行: jobName={}, taskId={}, spaceId={}", jobName, taskId,
          spaceId);
      return;
    }

    // 作业线程没有请求上下文：先回放任务所在空间，查询任务、落库、推送才都落在这个空间
    // 本次执行后没有下一次触发时间 = 一次性提醒已执行完，发完消息后要标记为已失效
    boolean lastFire = context.getNextFireTime() == null;
    SpaceContext.runWith(new SpaceScope(spaceId, space.getUid()),
        () -> dispatch(taskId, spaceId, lastFire));
  }

  /** 在任务归属空间下派发提醒 */
  private void dispatch(Long taskId, Long spaceId, boolean lastFire) {
    List<UserScheduledTaskModel> tasks = userScheduledTaskRepository
        .getList(new UserScheduledTaskParam().setId(taskId).setSpaceId(spaceId));
    if (tasks.isEmpty()) {
      log.warn("用户定时任务不存在，跳过执行: taskId={}", taskId);
      return;
    }
    UserScheduledTaskModel task = tasks.get(0);
    if (!UserScheduledTaskStatus.ACTIVE.equals(task.getStatus())) {
      log.info("用户定时任务已停用，跳过执行: taskId={}, status={}", taskId, task.getStatus());
      return;
    }

    userScheduledTaskNotifier.sendToTarget(task);
    if (lastFire) {
      // 一次性提醒已执行完：状态置为已失效，并从调度器摘除作业
      task.setStatus(UserScheduledTaskStatus.EXPIRED).setUpdatedUserId(0L);
      userScheduledTaskRepository.update(task);
      try {
        userScheduledTaskScheduler.unregister(task.getId());
      } catch (SchedulerException e) {
        // 消息已经发出，摘除失败只影响调度器里的残留作业，不回滚失效状态
        log.warn("一次性提醒已失效，但摘除调度器作业失败: taskId={}", task.getId(), e);
      }
      log.info("一次性提醒已执行完，标记为已失效: taskId={}", task.getId());
    }
  }
}
