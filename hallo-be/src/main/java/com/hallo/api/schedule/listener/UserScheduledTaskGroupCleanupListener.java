package com.hallo.api.schedule.listener;

import java.util.List;

import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import com.hallo.api.common.enums.UserType;
import com.hallo.api.common.event.GroupDeletedEvent;
import com.hallo.api.schedule.mapper.model.UserScheduledTaskModel;
import com.hallo.api.schedule.mapper.parameter.UserScheduledTaskParam;
import com.hallo.api.schedule.repository.UserScheduledTaskRepository;
import com.hallo.api.schedule.service.UserScheduledTaskScheduler;
import com.hallo.fw.context.SpaceContext;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 群被删时清理发到该群的计划任务：先摘触发器，再删记录。
 *
 * <p>与删群同一个事务、同一线程（见 {@link GroupDeletedEvent}），空间取自 {@link SpaceContext}；
 * 清理失败只记日志，不能让删群回滚。
 *
 * @author zhangxiaofeng
 * @create 2026年10月19日
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class UserScheduledTaskGroupCleanupListener {

  private final UserScheduledTaskRepository userScheduledTaskRepository;
  private final UserScheduledTaskScheduler userScheduledTaskScheduler;

  @EventListener
  public void onGroupDeleted(GroupDeletedEvent event) {
    try {
      // 先查出来，再逐条摘触发器、删记录（没有按目标批量删的接口）
      List<UserScheduledTaskModel> tasks = userScheduledTaskRepository.getList(
          new UserScheduledTaskParam().setChatType(UserType.GROUP).setTargetId(event.groupId())
              .setSpaceId(SpaceContext.requireSpaceId()));
      for (UserScheduledTaskModel task : tasks) {
        try {
          userScheduledTaskScheduler.unregister(task.getId());
        } catch (Exception e) {
          // 触发器摘不掉也继续删记录：作业找不到任务会自己跳过
          log.warn("摘除群提醒任务触发器失败: taskId={}", task.getId(), e);
        }
        userScheduledTaskRepository.delete(task.getId());
      }
      log.info("群已删除，清理群提醒任务: groupId={}, 删除记录={}", event.groupId(), tasks.size());
    } catch (Exception e) {
      log.error("清理群提醒任务失败，已跳过: groupId={}", event.groupId(), e);
    }
  }
}
