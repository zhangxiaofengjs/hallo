package com.hallo.api.schedule.notify;

import org.springframework.stereotype.Component;

import com.hallo.api.common.enums.UserType;
import com.hallo.api.components.bot.HalloBotMessageSender;
import com.hallo.api.schedule.mapper.model.UserScheduledTaskModel;

import lombok.RequiredArgsConstructor;

/**
 * 用户计划任务的机器人消息：到点后把提醒正文发到任务的目标会话（私聊归属用户 / 群聊）。
 *
 * <p>
 * 只处理计划任务相关的文案与目标选择，实际投递复用
 * {@link HalloBotMessageSender}（hallobot 私聊/群聊共通逻辑）。
 *
 * @author zhangxiaofeng
 * @create 2026年10月28日
 */
@Component
@RequiredArgsConstructor
public class UserScheduledTaskNotifier {

  /** 提醒正文统一在这里拼：标题 + 用户填写的提醒内容（按 Markdown 渲染） */
  private static final String REMINDER_TEMPLATE = "⏰ **提醒**\n\n---\n\n%s";

  private final HalloBotMessageSender halloBotMessageSender;

  /**
   * 发到任务的目标会话：私聊归属用户 / 群聊（群被删时任务已清掉，这里由共通层兜底跳过）。
   *
   * @param task 到点的用户计划任务
   */
  public void sendToTarget(UserScheduledTaskModel task) {
    String markdown = String.format(REMINDER_TEMPLATE, task.getRequirement());
    if (UserType.GROUP.equals(task.getChatType())) {
      halloBotMessageSender.send(UserType.GROUP, task.getTargetId(), markdown);
    } else {
      halloBotMessageSender.send(UserType.USER, task.getOwnerId(), markdown);
    }
  }
}
