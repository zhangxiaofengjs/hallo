<template>
  <v-btn icon="mdi-cog" color="primary" variant="text" title="群管理" @click="handleClick" />
</template>

<script lang="ts" setup>
  import { openGroupSettingsDialog } from '@/views/chat/features/group-settings/groupSettingsDialogs'
  import { useSessionContext } from '@/views/chat/composables/session/sessionContext'

  /** 群设置入口：群 uid 取自会话对象，弹窗自己读名录 */
  const ctx = useSessionContext()

  const handleClick = () => {
    const groupUid = ctx.user?.uid
    if (groupUid) openGroupSettingsDialog(groupUid)
  }
</script>
