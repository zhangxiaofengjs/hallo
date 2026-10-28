package com.hallo.api.schedule.notify;

import java.util.List;
import java.util.Locale;

import org.springframework.stereotype.Component;

import com.hallo.api.common.enums.UserType;
import com.hallo.api.components.bot.HalloBotMessageSender;
import com.hallo.api.schedule.mapper.model.SpaceNotifyUserModel;
import com.hallo.api.schedule.mapper.model.SpaceQuotaWarningModel;
import com.hallo.fw.context.SpaceContext;
import com.hallo.fw.context.SpaceScope;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 空间配额告警通知：用量达到阈值的空间，以 hallobot 私聊通知空间拥有者/管理员与全局管理员。
 *
 * <p>
 * 消息按空间隔离，必须在目标空间上下文内发送；单个接收人失败只记录日志，不影响其他人。
 *
 * @author zhangxiaofeng
 * @create 2026年10月28日
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SpaceQuotaNotifier {

  private static final String[] SIZE_UNITS = { "B", "KB", "MB", "GB", "TB", "PB" };

  private final HalloBotMessageSender halloBotMessageSender;

  /**
   * 通知一个超阈值空间的所有接收人。
   *
   * @param warning 超阈值空间
   * @param users 接收人（空间拥有者/管理员 + 全局管理员）
   * @param warnPercent 告警阈值（百分比），仅用于消息文案
   */
  public void notifySpace(SpaceQuotaWarningModel warning, List<SpaceNotifyUserModel> users,
      int warnPercent) {
    if (warning == null || warning.getSpaceId() == null || warning.getSpaceUid() == null) {
      return;
    }
    if (users == null || users.isEmpty()) {
      log.warn("空间配额告警无接收人，跳过通知: spaceUid={}", warning.getSpaceUid());
      return;
    }
    String markdown = buildMarkdown(warning, warnPercent);
    SpaceScope scope = new SpaceScope(warning.getSpaceId(), warning.getSpaceUid());
    int sent = 0;
    for (SpaceNotifyUserModel user : users) {
      if (user == null || user.getUserId() == null) {
        continue;
      }
      try {
        SpaceContext.runWith(scope,
            () -> halloBotMessageSender.send(UserType.USER, user.getUserId(), markdown));
        sent++;
      } catch (Exception e) {
        log.warn("空间配额告警通知失败: spaceUid={}, userId={}, err={}", warning.getSpaceUid(),
            user.getUserId(), e.getMessage());
      }
    }
    log.info("空间配额告警已通知: spaceUid={}, 用量={}%, 成功={}/{}", warning.getSpaceUid(),
        warning.getUsagePercent(), sent, users.size());
  }

  private String buildMarkdown(SpaceQuotaWarningModel warning, int warnPercent) {
    long usedBytes = warning.getUsedBytes() == null ? 0L : warning.getUsedBytes();
    long quotaBytes = warning.getQuotaBytes() == null ? 0L : warning.getQuotaBytes();
    String percent = warning.getUsagePercent() == null ? "-" : String.valueOf(warning.getUsagePercent());
    return "⚠️ **空间用量告警**\n\n---\n\n"
        + "空间「" + warning.getName() + "」已使用 " + formatBytes(usedBytes) + " / "
        + formatBytes(quotaBytes) + "（" + percent + "%），已达到告警阈值 " + warnPercent + "%。\n\n"
        + "请及时清理无用文件，或联系系统管理员调整该空间的配额。";
  }

  private static String formatBytes(long bytes) {
    if (bytes < 1024) {
      return bytes + " B";
    }
    double value = bytes;
    int unit = 0;
    while (value >= 1024 && unit < SIZE_UNITS.length - 1) {
      value /= 1024;
      unit++;
    }
    return String.format(Locale.ROOT, "%.1f %s", value, SIZE_UNITS[unit]);
  }
}
