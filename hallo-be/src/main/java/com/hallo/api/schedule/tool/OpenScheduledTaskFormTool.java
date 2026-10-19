package com.hallo.api.schedule.tool;

import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.TextStyle;
import java.util.Locale;
import java.util.Map;

import org.springframework.stereotype.Component;

import com.hallo.api.common.enums.UserScheduledTaskStatus;
import com.hallo.api.components.ai.AiLocalTool;
import com.hallo.api.components.ai.AiToolContext;
import com.hallo.api.schedule.dto.request.AddScheduledTaskRequest;
import com.hallo.api.schedule.mapper.model.UserScheduledTaskModel;
import com.hallo.api.schedule.service.UserScheduledTaskScheduler;
import com.hallo.api.schedule.service.UserScheduledTaskService;
import com.hallo.api.shared.mapper.model.UserRepositoryModel;
import com.hallo.api.shared.repository.UserRepository;
import com.hallo.fw.exception.BizException;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * AI 本地工具：直接为用户新建计划任务，并让机器人以秘书口吻回一条确认消息，
 * 带上下次提醒的时间（含时区）与提醒内容。
 *
 * <p>
 * 工具回调跑在异步线程上，没有登录请求上下文：用户由 toolContext 里的 uid 解析，
 * 空间由 {@code SpaceAwareToolCallback} 回放，cron 时刻按触发消息的客户端时区解释。
 *
 * @author zhangxiaofeng
 * @create 2026年10月16日
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class OpenScheduledTaskFormTool implements AiLocalTool {

  /** 触发时刻只显示时分 */
  private static final DateTimeFormatter TIME_FORMATTER = DateTimeFormatter.ofPattern("HH:mm");
  /** 跨天时显示完整日期与时分 */
  private static final DateTimeFormatter DATE_TIME_FORMATTER = DateTimeFormatter.ofPattern("yyyy年M月d日 HH:mm");

  /** 常见时区的口语化名称；没列到的用 Java 的中文时区全称兜底 */
  private static final Map<String, String> ZONE_LABELS = Map.ofEntries(
      Map.entry("Asia/Shanghai", "北京时间"),
      Map.entry("Asia/Chongqing", "北京时间"),
      Map.entry("Asia/Harbin", "北京时间"),
      Map.entry("Asia/Urumqi", "乌鲁木齐时间"),
      Map.entry("Asia/Hong_Kong", "香港时间"),
      Map.entry("Asia/Macau", "澳门时间"),
      Map.entry("Asia/Taipei", "台北时间"),
      Map.entry("Asia/Tokyo", "日本时间"),
      Map.entry("Asia/Seoul", "韩国时间"),
      Map.entry("Asia/Singapore", "新加坡时间"),
      Map.entry("Asia/Bangkok", "曼谷时间"),
      Map.entry("Asia/Kolkata", "印度时间"),
      Map.entry("Asia/Dubai", "迪拜时间"),
      Map.entry("Europe/London", "伦敦时间"),
      Map.entry("Europe/Paris", "巴黎时间"),
      Map.entry("Europe/Berlin", "柏林时间"),
      Map.entry("Europe/Moscow", "莫斯科时间"),
      Map.entry("America/New_York", "纽约时间"),
      Map.entry("America/Chicago", "芝加哥时间"),
      Map.entry("America/Denver", "丹佛时间"),
      Map.entry("America/Los_Angeles", "洛杉矶时间"),
      Map.entry("America/Sao_Paulo", "圣保罗时间"),
      Map.entry("Australia/Sydney", "悉尼时间"),
      Map.entry("Australia/Perth", "珀斯时间"),
      Map.entry("Pacific/Auckland", "奥克兰时间"),
      Map.entry("UTC", "UTC"),
      Map.entry("Etc/UTC", "UTC"));

  /** ai.tools 配置里 handler 的值（沿用旧名，避免已有配置失效） */
  public static final String HANDLER = "open_scheduled_task_form";

  private final UserRepository userRepository;
  private final UserScheduledTaskService userScheduledTaskService;
  private final UserScheduledTaskScheduler userScheduledTaskScheduler;

  @Override
  public String name() {
    return HANDLER;
  }

  @Override
  public String call(Map<String, Object> input, Map<String, Object> context) {
    String userUid = AiLocalTool.text(context.get(AiToolContext.USER_UID));
    if (userUid.isEmpty()) {
      return "保存失败：无法确定当前用户，请让用户重新说一次需求。";
    }
    String requirement = AiLocalTool.text(input.get("requirement"));
    if (requirement.isEmpty()) {
      return "保存失败：请让用户补充提醒内容。";
    }
    String cronExpression = AiLocalTool.text(input.get("cronExpression"));
    if (cronExpression.isEmpty()) {
      return "保存失败：请让用户补充提醒时间。";
    }
    UserRepositoryModel user = userRepository.getUserByUid(userUid);
    if (user == null || user.getId() == null) {
      return "保存失败：无法确定当前用户，请让用户重新说一次需求。";
    }

    AddScheduledTaskRequest request = new AddScheduledTaskRequest();
    request.setRequirement(requirement);
    request.setCronExpression(cronExpression);
    request.setStatus(UserScheduledTaskStatus.ACTIVE);
    request.setChatType(AiLocalTool.text(context.get(AiToolContext.CHAT_TYPE)));
    request.setTargetUid(AiLocalTool.text(context.get(AiToolContext.CHAT_UID)));
    request.setTimeZone(AiLocalTool.text(context.get(AiToolContext.TIME_ZONE)));

    UserScheduledTaskModel task;
    try {
      task = userScheduledTaskService.addTask(user.getId(), request);
    } catch (BizException e) {
      log.warn("AI 新建计划任务失败: userUid={}, requirement={}, reason={}", userUid, requirement,
          e.getMessage());
      return "保存失败：" + e.getMessage() + "。请把原因告诉用户，并询问是否需要调整。";
    }

    String message = secretaryMessage(requirement, task);
    return "请只回复这一句（不要改写、不要补充）：" + message;
  }

  /** 秘书口吻的保存确认：带上下次提醒时间（含时区）与提醒内容 */
  private String secretaryMessage(String requirement, UserScheduledTaskModel task) {
    String when = describeNextFireTime(
        userScheduledTaskScheduler.getNextFireTimeMillis(task.getId()), task.getTimeZone());
    if (when.isEmpty()) {
      return "好的，提醒已经保存，我会按时提醒您：**" + requirement + "**";
    }
    return "好的，提醒已经保存，我将会在 **" + when + "(" + zoneLabel(task.getTimeZone())
        + ")**，提醒您：**" + requirement + "**";
  }

  /**
   * 下次触发时间按任务时区转成自然语言：今天 / 明天 / 具体日期。
   *
   * @return 空串表示暂时取不到下次触发时间
   */
  private String describeNextFireTime(Long fireTimeMillis, String timeZone) {
    if (fireTimeMillis == null) {
      return "";
    }
    ZoneId zone = zoneOf(timeZone);
    ZonedDateTime fireTime = Instant.ofEpochMilli(fireTimeMillis).atZone(zone);
    ZonedDateTime now = ZonedDateTime.now(zone);
    if (fireTime.toLocalDate().equals(now.toLocalDate())) {
      return "今天 " + fireTime.format(TIME_FORMATTER);
    }
    if (fireTime.toLocalDate().equals(now.toLocalDate().plusDays(1))) {
      return "明天 " + fireTime.format(TIME_FORMATTER);
    }
    return fireTime.format(DATE_TIME_FORMATTER);
  }

  /** 任务时区由服务层归一化过；异常时退回服务器时区，避免确认消息失败 */
  private ZoneId zoneOf(String timeZone) {
    if (timeZone == null || timeZone.isBlank()) {
      return ZoneId.systemDefault();
    }
    try {
      return ZoneId.of(timeZone);
    } catch (Exception e) {
      return ZoneId.systemDefault();
    }
  }

  /** 时区的口语化名称：常见时区用映射，其余用中文全称兜底 */
  private String zoneLabel(String timeZone) {
    ZoneId zone = zoneOf(timeZone);
    String label = ZONE_LABELS.get(zone.getId());
    if (label != null) {
      return label;
    }
    String display = zone.getDisplayName(TextStyle.FULL, Locale.SIMPLIFIED_CHINESE);
    return display == null || display.isBlank() ? zone.getId() : display;
  }
}
