import { UserEventTypeEnum } from '@/enums/eventTypeEnum'
import { UserEnum } from '@/enums/userEnum'
import type { WsEvent } from '@/services/webSocketClient'
import ScheduledTaskButton from '@/views/chat/features/scheduled-task/ScheduledTaskButton.vue'
import {
  closeScheduledTaskDialogs,
  openScheduledTaskFormDialog,
  openScheduledTaskListDialog,
} from '@/views/chat/features/scheduled-task/scheduledTaskDialogs'
import { createScheduledTaskForm } from '@/views/chat/features/scheduled-task/scheduledTaskForm'
import type { SessionContext } from '@/views/chat/composables/session/sessionContext'
import type { SessionFeature } from '@/views/chat/features/types'

/** 机器人推来的计划任务事件：带预填值或一览范围 */
interface ScheduledTaskEvent extends WsEvent {
  requirement?: unknown
  cronExpression?: unknown
  chatType?: unknown
  targetUid?: unknown
}

/** 任务提醒只对群聊和机器人单聊开放（调用调度工具的是机器人） */
function canUseScheduledTask(ctx: SessionContext) {
  return (
    ctx.user?.type === UserEnum.GROUP ||
    (ctx.user?.type === UserEnum.USER && ctx.user.isBot === true)
  )
}

const textOrNull = (value: unknown): string | null =>
  typeof value === 'string' && value ? value : null

/** 任务提醒：输入区入口 + 机器人推来的新建/一览画面 */
export const scheduledTaskFeature: SessionFeature = {
  id: 'scheduled-task',
  order: 110,
  // 事件由机器人全局推送，交给当前主会话面板处理；是否显示入口由会话类型决定
  when: (ctx) => ctx.mode === 'main',
  actions: (ctx) =>
    canUseScheduledTask(ctx)
      ? [{ id: 'scheduled-task', placement: 'input', component: ScheduledTaskButton }]
      : [],
  onEvent: (event) => {
    const data = event as ScheduledTaskEvent
    if (data.eventType === UserEventTypeEnum.SCHEDULED_TASK_FORM_OPEN) {
      openScheduledTaskFormDialog(
        createScheduledTaskForm({
          requirement: typeof data.requirement === 'string' ? data.requirement : '',
          cronExpression: typeof data.cronExpression === 'string' ? data.cronExpression : '',
          chatType: textOrNull(data.chatType),
          targetUid: textOrNull(data.targetUid),
        })
      )
    } else if (data.eventType === UserEventTypeEnum.SCHEDULED_TASK_LIST_OPEN) {
      openScheduledTaskListDialog({
        chatType: textOrNull(data.chatType),
        targetUid: textOrNull(data.targetUid),
      })
    }
  },
  onDispose: () => closeScheduledTaskDialogs(),
}
