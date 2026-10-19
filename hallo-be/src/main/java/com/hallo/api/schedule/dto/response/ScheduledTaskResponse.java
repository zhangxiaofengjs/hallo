package com.hallo.api.schedule.dto.response;

import com.hallo.api.common.enums.UserScheduledTaskStatus;

import lombok.Data;
import lombok.experimental.Accessors;

/**
 * 计划任务响应
 *
 * <p>触发时间统一用 epoch 毫秒（绝对时刻），由前端按查看者所在时区渲染。
 *
 * @author zhangxiaofeng
 * @create 2026年10月16日
 */
@Data
@Accessors(chain = true)
public class ScheduledTaskResponse {
  private Long id;
  /** 事件内容 */
  private String requirement;
  /** 触发 Cron 表达式 */
  private String cronExpression;
  /** 触发时区（IANA）：cron 里的时刻按它解释；前端展示「触发规则」时带上 */
  private String timeZone;
  /** 是否可执行 ACTIVE=启用 UNACTIVE=停用 */
  private UserScheduledTaskStatus status;
  /** 上次触发时间（epoch 毫秒）；从未触发过为 null */
  private Long lastFireTime;
  /** 下次触发时间（epoch 毫秒）；停用或无后续触发为 null */
  private Long nextFireTime;
}
