import type { CronRepeatTypeEnum, CronTimeModeEnum } from '@/enums/scheduledTaskEnum'

// 用户计划任务
export interface ScheduledTask {
  id: number
  // 事件内容（到点后机器人发出的提醒内容）
  requirement: string
  // 触发 Cron 表达式
  cronExpression: string
  // 触发时区（IANA）：cron 里的时刻按它解释
  timeZone?: string
  // 是否可执行 ACTIVE-启用 UNACTIVE-停用
  status: string
  // 上次触发时间；从未触发过为 null
  lastFireTime: number | null
  // 下次触发时间（epoch 毫秒）；停用或没有下次为 null
  nextFireTime: number | null
}

// 计划任务表单（新建 / 编辑共用）
export interface ScheduledTaskForm {
  // 新建时为空
  id: number | null
  requirement: string
  cronExpression: string
  status: string
  // 提醒发到哪类会话：GROUP=当前群，空/其它=私聊归属用户；只有新建时生效，编辑不改目标
  chatType?: string | null
  // 群提醒时的群 uid（只在新建时生效）
  targetUid?: string | null
  // 触发时区（IANA）：编辑器里的时刻按这个时区解释，保存时带上
  timeZone?: string
}

// cron 编辑器的编辑状态；能完整拼成 cron 表达式的规则只有「每天 / 每周 / 每月」×「某个时刻 / 一段时间内重复」
export interface CronEditorState {
  // 时间模式：某个时刻 / 一段时间内重复
  timeMode: CronTimeModeEnum
  // 起始时间，HH:mm
  startTime: string
  // 结束时间（一段时间内重复时生效），HH:mm
  endTime: string
  // 重复间隔，单位分钟
  intervalMinutes: number
  // 重复样式：不重复（只提醒一次） / 每天 / 每周 / 每月
  repeatType: CronRepeatTypeEnum
  // 不重复时的提醒日期，yyyy-MM-dd
  oneShotDate: string
  // 星期几，Quartz 取值 1=周日 ... 7=周六
  weekdays: number[]
  // 每月几号，1-31
  monthDays: number[]
  // 每月最后一天
  lastDayOfMonth: boolean
}
