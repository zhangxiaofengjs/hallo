<template>
  <v-btn
    icon="mdi-phone"
    density="comfortable"
    variant="text"
    color="grey-darken-1"
    class="toolbar-btn ml-1 icon-hover-primary"
    :disabled="disabled"
    @click="handleClick"
  />
</template>

<script lang="ts" setup>
  import { useSessionContext } from '@/views/chat/composables/session/sessionContext'
  import { useVoiceCallStore } from '@/views/chat/features/voice-call/voiceCallStore'

  defineProps<{ disabled?: boolean }>()

  /** 输入区「语音通话」：只对当前单聊对方发起，通话状态与弹窗由特性自己维护 */
  const ctx = useSessionContext()
  const voiceCallStore = useVoiceCallStore()

  const handleClick = () => {
    const peer = ctx.user
    if (peer) void voiceCallStore.makeCall(peer)
  }
</script>
