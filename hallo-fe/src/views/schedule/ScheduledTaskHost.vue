<template>
  <!--
    计划任务画面宿主：常驻在布局里，统一接机器人推来的用户事件，
    并管两个弹窗（一览 / 新建·编辑）的开关。
  -->
  <ScheduledTaskListDialog
    ref="listDialogRef"
    v-model="scheduledTaskStore.listVisible"
    :chat-type="scheduledTaskStore.listChatType"
    :target-uid="scheduledTaskStore.listTargetUid"
    @add="openForm(null)"
    @edit="openForm"
  />
  <ScheduledTaskFormDialog v-model="formVisible" :task="formTask" @success="handleSaved" />
</template>

<script setup lang="ts">
  import { UserEventTypeEnum } from '@/enums/eventTypeEnum'
  import { ScheduledTaskStatusEnum } from '@/enums/scheduledTaskEnum'
  import { useScheduledTaskStore } from '@/stores/scheduledTaskStore'
  import { useWebSocketStore } from '@/stores/websocketStore'
  import type { ScheduledTask, ScheduledTaskForm } from '@/types/scheduledTask'
  import ScheduledTaskFormDialog from '@/views/schedule/ScheduledTaskFormDialog.vue'
  import ScheduledTaskListDialog from '@/views/schedule/ScheduledTaskListDialog.vue'
  import { onMounted, onUnmounted, ref } from 'vue'

  const websocketStore = useWebSocketStore()
  const scheduledTaskStore = useScheduledTaskStore()
  const listDialogRef = ref<InstanceType<typeof ScheduledTaskListDialog> | null>(null)

  const formVisible = ref(false)

  /** 新建草稿：id 为空；提醒默认发到打开一览时的会话（群聊里打开就回那个群） */
  const newDraft = (overrides: Partial<ScheduledTaskForm> = {}): ScheduledTaskForm => ({
    id: null,
    requirement: '',
    cronExpression: '',
    status: ScheduledTaskStatusEnum.ACTIVE,
    chatType: scheduledTaskStore.listChatType,
    targetUid: scheduledTaskStore.listTargetUid,
    ...overrides,
  })

  // 表单入参：新建时是草稿，编辑时是选中的任务
  const formTask = ref<ScheduledTaskForm>(newDraft())

  let unsubscribe: (() => void) | null = null

  const openForm = (task: ScheduledTask | null) => {
    formTask.value = task
      ? {
          id: task.id,
          requirement: task.requirement,
          cronExpression: task.cronExpression,
          status: task.status,
        }
      : newDraft()
    formVisible.value = true
  }

  // 机器人侧调用工具后推来的用户事件 → 打开对应画面
  const handleEvent = (type: string, data?: any) => {
    if (type !== 'event') return
    if (data?.eventType === UserEventTypeEnum.SCHEDULED_TASK_FORM_OPEN) {
      formTask.value = newDraft({
        requirement: data.requirement ?? '',
        cronExpression: data.cronExpression ?? '',
        chatType: data.chatType || null,
        targetUid: data.targetUid || null,
      })
      formVisible.value = true
    } else if (data?.eventType === UserEventTypeEnum.SCHEDULED_TASK_LIST_OPEN) {
      // 机器人同样带上触发会话，一览只显示提醒到这个会话的任务
      scheduledTaskStore.openList(data.chatType || null, data.targetUid || null)
    }
  }

  const handleSaved = () => {
    // 一览开着时跟着刷新；没开则下次打开自动重拉
    if (scheduledTaskStore.listVisible) void listDialogRef.value?.reload()
  }

  onMounted(() => {
    unsubscribe = websocketStore.subscribe(handleEvent)
  })

  onUnmounted(() => {
    if (unsubscribe) {
      unsubscribe()
      unsubscribe = null
    }
  })
</script>
