<template>
  <v-btn
    icon="mdi-calendar-clock"
    density="comfortable"
    variant="text"
    color="grey-darken-1"
    class="toolbar-btn ml-1 icon-hover-primary"
    title="任务提醒"
    :disabled="disabled"
    @click="handleClick"
  />
</template>

<script lang="ts" setup>
  import { UserEnum } from '@/enums/userEnum'
  import { openScheduledTaskListDialog } from '@/views/chat/features/scheduled-task/scheduledTaskDialogs'
  import { useSessionContext } from '@/views/chat/composables/session/sessionContext'

  defineProps<{ disabled?: boolean }>()

  /** 输入区「任务提醒」：一览只显示提醒到当前会话的任务（群聊按群过滤，私聊看发给自己的） */
  const ctx = useSessionContext()

  const handleClick = () => {
    const inGroup = ctx.user?.type === UserEnum.GROUP
    openScheduledTaskListDialog({
      chatType: inGroup ? 'GROUP' : 'USER',
      targetUid: inGroup ? (ctx.user?.uid ?? null) : null,
    })
  }
</script>
