<template>
  <v-btn
    icon="mdi-clipboard-text-outline"
    density="comfortable"
    variant="text"
    color="grey-darken-1"
    class="toolbar-btn ml-1 icon-hover-primary"
    title="发起群签到"
    @click="handleClick"
  />
</template>

<script lang="ts" setup>
  import { useCheckinCreateDialog } from '@/views/chat/features/checkin/useCheckinCreateDialog'
  import { useSessionContext } from '@/views/chat/composables/session/sessionContext'

  /** 输入区「发起群签到」：命令式创建弹窗，按钮与动作同处输入区 */
  const ctx = useSessionContext()
  const openCreateCheckin = useCheckinCreateDialog()

  const handleClick = () => {
    const uid = ctx.user?.uid
    if (uid) openCreateCheckin(uid)
  }
</script>
