package com.hallo.api.schedule.config;

import java.util.List;

import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import com.hallo.api.common.enums.UserScheduledTaskStatus;
import com.hallo.api.schedule.mapper.model.UserScheduledTaskModel;
import com.hallo.api.schedule.mapper.parameter.UserScheduledTaskParam;
import com.hallo.api.schedule.repository.UserScheduledTaskRepository;
import com.hallo.api.schedule.service.UserScheduledTaskScheduler;
import com.hallo.api.shared.mapper.model.SpaceRepositoryModel;
import com.hallo.api.shared.repository.SpaceRepository;
import com.hallo.fw.context.SpaceContext;
import com.hallo.fw.context.SpaceScope;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 应用启动时把用户定时任务动态注册到内存调度器。
 *
 * <p>
 * 用户任务不写入作业定义表 t_batch_job_definitions，直接以
 * {@code USER_TASK_<任务ID>} / 分组 {@code USER_TASK} 注册到 Quartz。
 *
 * <p>
 * 启动是系统路径、没有空间上下文：一次读出全部空间的活跃任务，注册时作业数据取任务行上的空间ID，
 * 到点由派发作业按 ID 回放空间。
 *
 * @author zhangxiaofeng
 * @create 2026年10月16日
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class UserScheduledTaskRecoveryConfig {

  private final UserScheduledTaskScheduler userScheduledTaskScheduler;
  private final UserScheduledTaskRepository userScheduledTaskRepository;
  private final SpaceRepository spaceRepository;

  @EventListener(ApplicationReadyEvent.class)
  public void onApplicationReady() {
    log.info("开始恢复用户定时任务到内存调度器...");
    List<UserScheduledTaskModel> tasks;
    try {
      // 启动线程没有空间上下文：仓储层看到没有上下文就不拼空间谓词，一次读回全部空间的活跃任务
      tasks = userScheduledTaskRepository
          .getList(new UserScheduledTaskParam().setStatus(UserScheduledTaskStatus.ACTIVE));
    } catch (Exception e) {
      // 读不到任务（如表未建）只影响本功能，不阻断系统其余部分启动
      log.error("读取用户定时任务失败，本次不恢复: {}", e.getMessage(), e);
      return;
    }

    int registered = 0;
    int expired = 0;
    for (UserScheduledTaskModel task : tasks) {
      try {
        // 一次性任务可能已经执行完但状态还是 ACTIVE（例如停机期间错过触发）：先标记失效，不再注册
        if (!userScheduledTaskScheduler.hasNextFireTime(task)) {
          if (task.getSpaceId() == null) {
            log.warn("一次性提醒已过期，但任务缺少空间ID，跳过标记: taskId={}", task.getId());
            continue;
          }
          SpaceRepositoryModel space = spaceRepository.getSpace(task.getSpaceId());
          if (space == null || space.getUid() == null || space.getUid().isBlank()) {
            log.warn("一次性提醒已过期，但任务所属空间不存在，跳过标记: taskId={}, spaceId={}",
                task.getId(), task.getSpaceId());
            continue;
          }
          SpaceContext.runWith(new SpaceScope(task.getSpaceId(), space.getUid()), () -> {
            task.setStatus(UserScheduledTaskStatus.EXPIRED).setUpdatedUserId(0L);
            userScheduledTaskRepository.update(task);
          });
          log.info("启动清理：一次性提醒已过期，标记为已失效: taskId={}", task.getId());
          expired++;
          continue;
        }
        userScheduledTaskScheduler.register(task);
        registered++;
      } catch (Exception e) {
        // 单条用户数据异常不阻断系统启动
        log.error("注册用户定时任务失败，已跳过: taskId={}, cron={}", task.getId(), task.getCronExpression(), e);
      }
    }
    log.info("用户定时任务恢复完成: 活跃={}, 已失效={}", registered, expired);
  }
}
