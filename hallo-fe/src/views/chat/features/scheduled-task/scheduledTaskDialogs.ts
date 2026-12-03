import type { ScheduledTask, ScheduledTaskForm } from '@/types/scheduledTask'
import { mountAppComponent } from '@/utils/mountAppComponent'
import ScheduledTaskFormDialog from '@/views/chat/features/scheduled-task/ScheduledTaskFormDialog.vue'
import ScheduledTaskListDialog from '@/views/chat/features/scheduled-task/ScheduledTaskListDialog.vue'
import {
  createScheduledTaskForm,
  toScheduledTaskForm,
} from '@/views/chat/features/scheduled-task/scheduledTaskForm'

/** 一览的展示范围：GROUP=本群，USER=当前私聊；全空表示不限 */
export interface ScheduledTaskScope {
  chatType: string | null
  targetUid: string | null
}

// 两个弹窗各自单例：重复打开时复用，关闭时销毁
let listDestroy: (() => void) | null = null
let formDestroy: (() => void) | null = null
/** 一览暴露的刷新方法：新建/编辑保存后跟着刷新 */
let reloadList: (() => Promise<void>) | null = null

/** 打开「任务提醒」一览；范围内新建任务默认发到当前会话 */
export function openScheduledTaskListDialog(scope: ScheduledTaskScope) {
  if (listDestroy) return
  listDestroy = mountAppComponent(ScheduledTaskListDialog, {
    modelValue: true,
    chatType: scope.chatType,
    targetUid: scope.targetUid,
    onReady: (reload: () => Promise<void>) => {
      reloadList = reload
    },
    onAdd: () => openScheduledTaskFormDialog(createScheduledTaskForm(scope)),
    onEdit: (task: ScheduledTask) => openScheduledTaskFormDialog(toScheduledTaskForm(task)),
    'onUpdate:modelValue': (visible: boolean) => {
      if (!visible) closeList()
    },
  })
}

/** 打开新建/编辑弹窗（可重复调用；旧实例先关闭） */
export function openScheduledTaskFormDialog(form: ScheduledTaskForm) {
  closeForm()
  formDestroy = mountAppComponent(ScheduledTaskFormDialog, {
    modelValue: true,
    task: form,
    onSuccess: () => {
      void reloadList?.()
    },
    'onUpdate:modelValue': (visible: boolean) => {
      if (!visible) closeForm()
    },
  })
}

/** 离开会话时统一关闭（弹窗挂在树外） */
export function closeScheduledTaskDialogs() {
  closeList()
  closeForm()
}

function closeList() {
  listDestroy?.()
  listDestroy = null
  reloadList = null
}

function closeForm() {
  formDestroy?.()
  formDestroy = null
}
