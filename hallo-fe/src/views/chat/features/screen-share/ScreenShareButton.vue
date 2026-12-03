<template>
  <v-btn
    icon="mdi-monitor-share"
    density="comfortable"
    variant="text"
    color="grey-darken-1"
    class="toolbar-btn ml-1 icon-hover-primary"
    title="分享屏幕"
    :disabled="disabled"
    @click="handleClick"
  />
</template>

<script lang="ts" setup>
  import { useScreenShareStore } from '@/views/chat/features/screen-share/screenShareStore'
  import { useSessionContext } from '@/views/chat/composables/session/sessionContext'

  defineProps<{ disabled?: boolean }>()

  /** 输入区「分享屏幕」：只对当前单聊对方发起，共享状态与弹窗由特性自己维护 */
  const ctx = useSessionContext()
  const screenShareStore = useScreenShareStore()

  const handleClick = () => {
    const peer = ctx.user
    if (peer) void screenShareStore.startShare(peer)
  }
</script>
