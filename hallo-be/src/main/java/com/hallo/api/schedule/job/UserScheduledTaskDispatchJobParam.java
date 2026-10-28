package com.hallo.api.schedule.job;

import com.hallo.batch.job.BatchJobParam;

import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;

/**
 * 用户定时任务作业参数：随触发器一起进 {@code BaseBatchJob.KEY_PARAM}，作业线程按类型直接取。
 *
 * <p>
 * 作业线程没有请求上下文，所以任务ID与任务所在空间ID 都放在参数里；空间 uid 不存，
 * 执行时按空间ID 现查。
 *
 * @author zhangxiaofeng
 * @create 2026年10月19日
 */
@Data
@Accessors(chain = true)
@EqualsAndHashCode(callSuper = true)
public class UserScheduledTaskDispatchJobParam extends BatchJobParam {
  /** 用户定时任务ID(t_user_scheduled_task.c_id) */
  private Long taskId;
  /** 任务所在空间ID(t_user_scheduled_task.c_space_id)，作业线程回放空间上下文用 */
  private Long spaceId;
}
