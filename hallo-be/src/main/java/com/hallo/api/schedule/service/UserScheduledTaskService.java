package com.hallo.api.schedule.service;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.quartz.SchedulerException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.hallo.api.common.enums.UserScheduledTaskStatus;
import com.hallo.api.common.enums.UserType;
import com.hallo.api.schedule.dto.request.AddScheduledTaskRequest;
import com.hallo.api.schedule.dto.request.UpdateScheduledTaskRequest;
import com.hallo.api.schedule.dto.response.ScheduledTaskResponse;
import com.hallo.api.schedule.mapper.model.UserScheduledTaskModel;
import com.hallo.api.schedule.mapper.parameter.UserScheduledTaskParam;
import com.hallo.api.schedule.repository.UserScheduledTaskRepository;
import com.hallo.api.shared.mapper.model.GroupRepositoryModel;
import com.hallo.api.shared.mapper.parameter.GroupRepositoryParam;
import com.hallo.api.shared.repository.GroupRepository;
import com.hallo.api.shared.repository.UserGroupRepository;
import com.hallo.batch.mapper.model.BatchJobExecutionLogModel;
import com.hallo.batch.mapper.parameter.BatchJobExecutionLogParam;
import com.hallo.batch.repository.BatchJobExecutionLogRepository;
import com.hallo.batch.scheduler.BatchSchedulerManager;
import com.hallo.fw.context.SecurityContext;
import com.hallo.fw.context.SpaceContext;
import com.hallo.fw.exception.BizException;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 用户计划任务服务：列表查询、新增、修改、删除，并同步内存调度器。
 *
 * <p>
 * 所有操作都限定在当前登录用户自己的任务上；启用/停用、改 Cron、删除都要与 Quartz 保持一致。
 *
 * @author zhangxiaofeng
 * @create 2026年10月16日
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class UserScheduledTaskService {

  /** Cron 预览条数 */
  private static final int PREVIEW_COUNT = 3;

  private static final DateTimeFormatter DATE_TIME_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

  private final UserScheduledTaskRepository userScheduledTaskRepository;
  private final BatchJobExecutionLogRepository batchJobExecutionLogRepository;
  private final BatchSchedulerManager schedulerManager;
  private final UserScheduledTaskScheduler userScheduledTaskScheduler;
  private final GroupRepository groupRepository;
  private final UserGroupRepository userGroupRepository;

  /**
   * 当前登录用户的计划任务列表（含上次触发时间、下次触发时间）
   *
   * <p>
   * 从会话里打开一览时按该会话的提醒目标（{@code c_chat_type + c_target_id}）限定：
   * 群聊只看提醒到这个群的任务，私聊只看提醒给自己（归属用户）的任务；
   * 都不传则返回全部（如后台或未带上下文的场景）。
   *
   * @param chatType  会话类型：GROUP / USER；空则不限
   * @param targetUid 群聊时的群 uid（私聊忽略，目标固定为归属用户本人）
   */
  public List<ScheduledTaskResponse> listTasks(String chatType, String targetUid) {
    Long userId = SecurityContext.getUserId();
    UserScheduledTaskParam param = new UserScheduledTaskParam()
        .setOwnerId(userId).setSpaceId(SpaceContext.requireSpaceId());
    if (!applyListTarget(param, chatType, targetUid, userId)) {
      return List.of();
    }

    List<UserScheduledTaskModel> tasks = userScheduledTaskRepository.getList(param);
    if (tasks.isEmpty()) {
      return List.of();
    }

    // 一次取回全部任务最近一次执行时间（每个作业一条），避免逐条查询
    List<String> jobNames = tasks.stream().map(task -> userScheduledTaskScheduler.jobName(task.getId())).toList();
    Map<String, LocalDateTime> lastFireTimes = batchJobExecutionLogRepository
        .getList(new BatchJobExecutionLogParam().setJobNames(jobNames))
        .stream()
        .filter(logModel -> logModel.getStartTime() != null)
        .collect(Collectors.toMap(BatchJobExecutionLogModel::getJobName,
            BatchJobExecutionLogModel::getStartTime, (first, second) -> first));

    return tasks.stream().map(task -> new ScheduledTaskResponse()
        .setId(task.getId())
        .setRequirement(task.getRequirement())
        .setCronExpression(task.getCronExpression())
        .setTimeZone(task.getTimeZone())
        .setStatus(task.getStatus())
        // 都换成绝对时刻：前端按查看者本地时区渲染，跨时区看也对
        .setLastFireTime(toEpochMillis(
            lastFireTimes.get(userScheduledTaskScheduler.jobName(task.getId()))))
        .setNextFireTime(UserScheduledTaskStatus.ACTIVE.equals(task.getStatus())
            ? userScheduledTaskScheduler.getNextFireTimeMillis(task.getId())
            : null))
        .toList();
  }

  /** 执行日志里是服务器本地时间 → epoch 毫秒 */
  private Long toEpochMillis(LocalDateTime serverTime) {
    return serverTime == null ? null : serverTime.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
  }

  /**
   * 一览的显示范围：按打开一览的会话限定提醒目标。
   *
   * <p>
   * 群聊把群 uid 解析成群 id 后过滤；私聊的目标就是归属用户本人，直接按 ownerId 过滤。
   * 不传 chatType 时不加目标条件（保持「我的全部任务」的旧口径）。
   *
   * @return false 表示群标识缺失或群不存在，此时没有可显示的任务
   */
  private boolean applyListTarget(UserScheduledTaskParam param, String chatType, String targetUid,
      Long userId) {
    if (UserType.GROUP.name().equalsIgnoreCase(chatType)) {
      GroupRepositoryModel group = findGroupByUid(targetUid);
      if (group == null) {
        return false;
      }
      param.setChatType(UserType.GROUP).setTargetId(group.getId());
    } else if (UserType.USER.name().equalsIgnoreCase(chatType)) {
      param.setChatType(UserType.USER).setTargetId(userId);
    }
    return true;
  }

  /**
   * 预览 Cron 表达式接下来的触发时间（与调度器同一套 Quartz 引擎，按任务时区算）
   *
   * @param cronExpression 待校验的 Cron 表达式
   * @param timeZone       触发时区（IANA）；空则用服务器时区
   * @return 接下来 {@value #PREVIEW_COUNT} 次触发时间，格式 yyyy-MM-dd HH:mm:ss
   */
  public List<String> previewCron(String cronExpression, String timeZone) {
    String cron = normalizeCron(cronExpression);
    List<LocalDateTime> times;
    try {
      times = schedulerManager.nextFireTimes(cron, PREVIEW_COUNT, normalizeTimeZone(timeZone));
    } catch (IllegalArgumentException e) {
      throw new BizException("Cron 表达式不合法: " + cron);
    }
    if (times.isEmpty()) {
      throw new BizException("Cron 表达式已无后续触发时间: " + cron);
    }
    return times.stream().map(DATE_TIME_FORMATTER::format).toList();
  }

  /**
   * 新增计划任务：入库 + 启用时注册到调度器
   *
   * @return 落库后的任务（含自增 id 与解析后的提醒目标），供调用方继续使用
   */
  @Transactional
  public UserScheduledTaskModel addTask(AddScheduledTaskRequest request) {
    return addTask(SecurityContext.getUserId(), request);
  }

  /**
   * 以指定用户身份新增计划任务。
   *
   * <p>
   * AI 工具回调跑在异步线程上，没有登录请求上下文（{@link SecurityContext} 取不到人），
   * 由调用方先按 uid 解析出用户 id 再调这里。
   *
   * @param ownerId 任务归属用户 ID
   * @return 落库后的任务（含自增 id 与解析后的提醒目标）
   */
  @Transactional
  public UserScheduledTaskModel addTask(Long ownerId, AddScheduledTaskRequest request) {
    UserScheduledTaskModel task = new UserScheduledTaskModel()
        .setOwnerId(ownerId)
        .setRequirement(requireRequirement(request.getRequirement()))
        .setCronExpression(normalizeCron(request.getCronExpression()))
        .setTimeZone(normalizeTimeZone(request.getTimeZone()))
        .setStatus(normalizeStatus(request.getStatus()))
        .setCreatedUserId(ownerId)
        .setUpdatedUserId(ownerId);
    applyTarget(task, request.getChatType(), request.getTargetUid(), ownerId);

    userScheduledTaskRepository.add(task);
    if (UserScheduledTaskStatus.ACTIVE.equals(task.getStatus())) {
      register(task);
    }
    return task;
  }

  /**
   * 修改计划任务：入库 + 按最新内容同步调度器（停用则摘掉触发器）
   *
   * <p>
   * 提醒目标（私聊 / 群）建好后不改。
   */
  @Transactional
  public void updateTask(UpdateScheduledTaskRequest request) {
    UserScheduledTaskModel task = requireOwnTask(request.getId());
    task.setRequirement(requireRequirement(request.getRequirement()))
        .setCronExpression(normalizeCron(request.getCronExpression()))
        .setTimeZone(normalizeTimeZone(request.getTimeZone()))
        .setStatus(normalizeStatus(request.getStatus()))
        .setUpdatedUserId(SecurityContext.getUserId());

    userScheduledTaskRepository.update(task);
    if (UserScheduledTaskStatus.ACTIVE.equals(task.getStatus())) {
      register(task);
    } else {
      unregister(task.getId());
    }
  }

  /**
   * 删除计划任务：删除记录 + 从调度器移除（真删）
   */
  @Transactional
  public void deleteTask(Long id) {
    UserScheduledTaskModel task = requireOwnTask(id);
    userScheduledTaskRepository.delete(task.getId());
    unregister(task.getId());
  }

  /** 注册（或按最新 Cron 重注册）到调度器 */
  private void register(UserScheduledTaskModel task) {
    try {
      userScheduledTaskScheduler.register(task);
    } catch (SchedulerException e) {
      log.error("注册用户定时任务失败: taskId={}, cron={}", task.getId(), task.getCronExpression(), e);
      throw new BizException("计划任务注册失败，请稍后重试");
    }
  }

  /** 从调度器摘除任务 */
  private void unregister(Long taskId) {
    try {
      userScheduledTaskScheduler.unregister(taskId);
    } catch (SchedulerException e) {
      log.error("摘除用户定时任务失败: taskId={}", taskId, e);
      throw new BizException("计划任务取消失败，请稍后重试");
    }
  }

  /**
   * 解析提醒目标：GROUP 按群 uid 在空间内解析成群 id（并校验是群成员）；其余（含缺省）发给归属用户本人。
   */
  private void applyTarget(UserScheduledTaskModel task, String chatType, String targetUid, Long userId) {
    if (!UserType.GROUP.name().equalsIgnoreCase(chatType)) {
      task.setChatType(UserType.USER).setTargetId(userId);
      return;
    }
    if (targetUid == null || targetUid.isBlank()) {
      throw new BizException("群提醒缺少群标识");
    }
    GroupRepositoryModel group = findGroupByUid(targetUid);
    if (group == null) {
      throw new BizException("群组不存在: " + targetUid);
    }
    if (userGroupRepository.getRole(group.getId(), userId) == null) {
      throw new BizException("你不是该群成员，无法创建群提醒");
    }
    task.setChatType(UserType.GROUP).setTargetId(group.getId());
  }

  /** 按群 uid 在当前空间内查群；缺失或不存在返回 null */
  private GroupRepositoryModel findGroupByUid(String targetUid) {
    if (targetUid == null || targetUid.isBlank()) {
      return null;
    }
    return groupRepository.getGroupList(new GroupRepositoryParam().setUid(targetUid.trim())).stream()
        .findFirst().orElse(null);
  }

  /** 取当前登录用户自己的任务，不存在或不属于本人时抛业务异常 */
  private UserScheduledTaskModel requireOwnTask(Long id) {
    if (id == null) {
      throw new BizException("计划任务ID不能为空");
    }
    UserScheduledTaskModel task = userScheduledTaskRepository
        .getList(new UserScheduledTaskParam().setId(id).setSpaceId(SpaceContext.requireSpaceId())).stream()
        .findFirst().orElse(null);
    if (task == null || !SecurityContext.getUserId().equals(task.getOwnerId())) {
      throw new BizException("计划任务不存在");
    }
    return task;
  }

  /** 事件内容必填 */
  private String requireRequirement(String requirement) {
    String text = requirement == null ? "" : requirement.trim();
    if (text.isEmpty()) {
      throw new BizException("事件内容不能为空");
    }
    return text;
  }

  /** Cron 表达式必填且合法 */
  private String normalizeCron(String cronExpression) {
    String cron = cronExpression == null ? "" : cronExpression.trim();
    if (cron.isEmpty()) {
      throw new BizException("Cron 表达式不能为空");
    }
    try {
      schedulerManager.validateCron(cron);
    } catch (Exception e) {
      throw new BizException("Cron 表达式不合法: " + cron);
    }
    return cron;
  }

  /** 状态未传时默认启用 */
  private UserScheduledTaskStatus normalizeStatus(UserScheduledTaskStatus status) {
    return status == null ? UserScheduledTaskStatus.ACTIVE : status;
  }

  /**
   * 时区归一化：空则用服务器时区；非法时区直接报错。
   *
   * <p>
   * 不能用 {@code TimeZone.getTimeZone} 校验——它对非法 id 会静默退回 GMT，cron 就会跑偏。
   */
  private String normalizeTimeZone(String timeZone) {
    String zone = timeZone == null ? "" : timeZone.trim();
    if (zone.isEmpty()) {
      return ZoneId.systemDefault().getId();
    }
    try {
      return ZoneId.of(zone).getId();
    } catch (Exception e) {
      throw new BizException("时区不合法: " + timeZone);
    }
  }
}
