// 计划任务状态
export enum ScheduledTaskStatusEnum {
  ACTIVE = 'ACTIVE', // 启用
  UNACTIVE = 'UNACTIVE', // 停用
  EXPIRED = 'EXPIRED', // 已失效（一次性任务已执行完）
}

// cron 编辑器的重复样式
export enum CronRepeatTypeEnum {
  NONE = 'NONE', // 不重复（只提醒一次）
  DAILY = 'DAILY', // 每天
  WEEKLY = 'WEEKLY', // 每周
  MONTHLY = 'MONTHLY', // 每月
}

// cron 编辑器的时间模式
export enum CronTimeModeEnum {
  POINT = 'POINT', // 某个时刻
  RANGE = 'RANGE', // 一段时间内重复
}
