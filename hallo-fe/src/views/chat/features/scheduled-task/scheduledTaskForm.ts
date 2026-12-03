import { ScheduledTaskStatusEnum } from '@/enums/scheduledTaskEnum'
import type { ScheduledTask, ScheduledTaskForm } from '@/types/scheduledTask'

/** 新建草稿：id 为空；提醒默认发到打开弹窗时的会话 */
export function createScheduledTaskForm(
  overrides: Partial<ScheduledTaskForm> = {}
): ScheduledTaskForm {
  return {
    id: null,
    requirement: '',
    cronExpression: '',
    status: ScheduledTaskStatusEnum.ACTIVE,
    chatType: null,
    targetUid: null,
    ...overrides,
  }
}

/** 编辑：只回填可编辑字段，提醒目标只在新建时生效 */
export function toScheduledTaskForm(task: ScheduledTask): ScheduledTaskForm {
  return {
    id: task.id,
    requirement: task.requirement,
    cronExpression: task.cronExpression,
    status: task.status,
  }
}
