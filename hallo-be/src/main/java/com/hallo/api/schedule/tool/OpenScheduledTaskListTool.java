package com.hallo.api.schedule.tool;

import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.stereotype.Component;

import com.hallo.api.common.enums.UserEventType;
import com.hallo.api.components.ai.AiLocalTool;
import com.hallo.api.components.ai.AiToolContext;
import com.hallo.api.components.ws.WsMessageSender;

import lombok.RequiredArgsConstructor;

/**
 * AI 本地工具：为用户打开「计划任务一览」画面。
 *
 * <p>
 * 只推 {@link UserEventType#SCHEDULED_TASK_LIST_OPEN} 用户事件让前端弹窗，
 * 查看、修改、删除都在画面上完成。
 *
 * @author zhangxiaofeng
 * @create 2026年10月16日
 */
@Component
@RequiredArgsConstructor
public class OpenScheduledTaskListTool implements AiLocalTool {

  /** ai.tools 配置里 handler 的值 */
  public static final String HANDLER = "open_scheduled_task_list";

  private final WsMessageSender wsMessageSender;

  @Override
  public String name() {
    return HANDLER;
  }

  @Override
  public String call(Map<String, Object> input, Map<String, Object> context) {
    String userUid = AiLocalTool.text(context.get(AiToolContext.USER_UID));
    if (userUid.isEmpty()) {
      return "打开失败：无法确定当前用户。";
    }
    Map<String, Object> payload = new LinkedHashMap<>();
    payload.put("eventType", UserEventType.SCHEDULED_TASK_LIST_OPEN.name());
    payload.put("chatType", AiLocalTool.text(context.get(AiToolContext.CHAT_TYPE)));
    payload.put("targetUid", AiLocalTool.text(context.get(AiToolContext.CHAT_UID)));
    wsMessageSender.sendUserEvent(userUid, payload);
    return "已为用户打开『任务提醒一览』画面。请只回一句画面已打开，让用户在画面上查看、修改或删除。";
  }
}
