package com.hallo.api.common.constants;

/**
 * 
 * @author Hallo
 * @create 2026年8月20日 14:47:24
 */
public class HalloConstants {
  /** 系统机器人账号（需在 t_user 中预先种子初始化） */
  public static final String SYSTEM_BOT_ACCOUNT = "hallobot";

  /** 用户定时任务的 Quartz 作业分组（不在作业定义表中，动态注册） */
  public static final String USER_TASK_JOB_GROUP = "USER_TASK";

  /** 用户定时任务的 Quartz 作业名前缀，完整作业名为 USER_TASK_<任务ID> */
  public static final String USER_TASK_JOB_NAME_PREFIX = "USER_TASK_";

  private HalloConstants() {
  }
}
