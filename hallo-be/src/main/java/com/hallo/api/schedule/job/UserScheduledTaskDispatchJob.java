package com.hallo.api.schedule.job;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import org.quartz.JobDataMap;
import org.quartz.JobExecutionContext;
import org.springframework.beans.factory.annotation.Autowired;

import com.hallo.api.common.dto.Message;
import com.hallo.api.common.dto.MessageUserRef;
import com.hallo.api.common.dto.User;
import com.hallo.api.common.enums.MessageReadStatus;
import com.hallo.api.common.enums.MessageStatus;
import com.hallo.api.common.vo.MarkdownSegment;
import com.hallo.api.common.vo.MessageSegment;
import com.hallo.api.components.ws.WsMessageSender;
import com.hallo.api.schedule.mapper.model.UserScheduledTaskModel;
import com.hallo.api.schedule.mapper.parameter.UserScheduledTaskParam;
import com.hallo.api.schedule.repository.UserScheduledTaskRepository;
import com.hallo.api.shared.mapper.model.MessageRepositoryModel;
import com.hallo.api.shared.repository.UserMessageRepository;
import com.hallo.batch.job.BaseBatchJob;
import com.hallo.batch.job.BatchJobParam;
import com.hallo.fw.context.UserCache;
import com.hallo.fw.util.FWDate;

/**
 * 用户定时任务派发作业：到点后以机器人身份给任务归属用户发一条提醒消息（落库 + 推送）。
 *
 * @author zhangxiaofeng
 * @create 2026年10月16日
 */
public class UserScheduledTaskDispatchJob extends BaseBatchJob<BatchJobParam> {

  /** 用户定时任务ID在JobDataMap中的key */
  public static final String KEY_TASK_ID = "userScheduledTaskId";

  @Autowired
  private UserScheduledTaskRepository userScheduledTaskRepository;

  @Autowired
  private UserMessageRepository userMessageRepository;

  @Autowired
  private UserCache userCache;

  @Autowired
  private WsMessageSender wsMessageSender;

  @Override
  protected void doExecute(JobExecutionContext context, BatchJobParam param) {
    String jobName = context.getJobDetail().getKey().getName();
    JobDataMap dataMap = context.getMergedJobDataMap();
    Long taskId = dataMap.getLong(KEY_TASK_ID);
    if (taskId <= 0) {
      log.warn("用户定时任务缺少任务ID，跳过执行: jobName={}", jobName);
      return;
    }

    UserScheduledTaskParam taskParam = new UserScheduledTaskParam();
    taskParam.setId(taskId);
    List<UserScheduledTaskModel> tasks = userScheduledTaskRepository.getList(taskParam);
    if (tasks.isEmpty()) {
      log.warn("用户定时任务不存在，跳过执行: taskId={}", taskId);
      return;
    }
    UserScheduledTaskModel task = tasks.get(0);
    if (!"ACTIVE".equals(task.getStatus())) {
      log.info("用户定时任务已停用，跳过执行: taskId={}, status={}", taskId, task.getStatus());
      return;
    }

    User target = userCache.getUser(task.getUserId());
    if (target == null) {
      log.warn("用户定时任务归属用户不存在，跳过执行: taskId={}, userId={}", taskId, task.getUserId());
      return;
    }

    User bot = userCache.requireHalloBot();

    // 落库一条机器人发给归属用户的私聊消息
    List<MessageSegment> segments = new ArrayList<>();
    segments.add(new MarkdownSegment(task.getRequirement()));
    MessageRepositoryModel messageModel = new MessageRepositoryModel()
        .setFromId(bot.getId())
        .setToId(target.getId())
        .setContent(segments)
        .setThreadId(null)
        .setStatus(MessageStatus.NORMAL.getValue())
        .setRead(MessageReadStatus.UNREAD.getValue())
        .setTimestamp(LocalDateTime.now())
        .setCreatedUserId(bot.getId())
        .setUpdatedUserId(bot.getId());
    userMessageRepository.add(messageModel);

    // 实时推送
    Message message = new Message();
    message.setId(messageModel.getId());
    message.setFrom(MessageUserRef.of(bot));
    message.setTo(MessageUserRef.of(target));
    message.setContent(segments);
    message.setThreadId(null);
    message.setStatus(MessageStatus.NORMAL.getValue());
    message.setRead(MessageReadStatus.UNREAD.getValue());
    message.setTimestamp(FWDate.toEpochMs(messageModel.getTimestamp()));
    wsMessageSender.sendMessageEvent(target.getUid(), message);

    log.info("用户定时任务提醒已发送: taskId={}, toUid={}, messageId={}", taskId, target.getUid(),
        messageModel.getId());
  }
}
