<template>
  <!-- 来电 / 呼叫中 / 接通中 / 接通后大窗口（未最小化）：居中大面板 -->
  <v-dialog
    :model-value="
      state === VoiceCallState.INCOMING ||
      state === VoiceCallState.OUTGOING ||
      state === VoiceCallState.CONNECTING ||
      (state === VoiceCallState.CONNECTED && !minimized)
    "
    persistent
    max-width="320"
    :close-on-content-click="false"
  >
    <v-card class="voice-call-card d-flex flex-column align-center pa-6">
      <v-avatar
        size="72"
        :color="colorService.getAvatarColor(peer?.uid ?? '')"
        :text="peer?.nickname?.substring(0, 1)"
        :image="peer ? resolveAvatarUrl(peer.avatar) : undefined"
        class="mb-3"
        :class="{ 'voice-call-avatar--ringing': state === VoiceCallState.INCOMING }"
      />
      <div class="text-h6 font-weight-medium">{{ peer?.nickname || '...' }}</div>

      <!-- 状态区 -->
      <div class="text-body-1 text-medium-emphasis mt-1 d-flex align-center justify-center">
        <template v-if="state === VoiceCallState.INCOMING">来电中...</template>
        <template v-else-if="state === VoiceCallState.CONNECTING">
          <v-icon icon="mdi-loading" size="16" class="mr-1" spin />
          正在接通中...
        </template>
        <template v-else-if="state === VoiceCallState.CONNECTED">
          <v-icon icon="mdi-phone-in-talk" size="16" class="mr-1" />
          通话中 {{ formattedDuration }}
        </template>
        <template v-else>
          <v-icon icon="mdi-loading" size="16" class="mr-1" spin />
          呼叫中...
        </template>
      </div>

      <!-- 操作区 -->
      <div class="d-flex align-center justify-center ga-6 mt-6">
        <!-- 来电：拒绝 / 接听 -->
        <template v-if="state === VoiceCallState.INCOMING">
          <v-btn
            color="error"
            icon="mdi-phone-hangup"
            size="x-large"
            round
            @click="voiceCallStore.rejectCall()"
          />
          <v-btn
            color="success"
            icon="mdi-phone"
            size="x-large"
            round
            @click="voiceCallStore.acceptCall()"
          />
        </template>
        <!-- 接通中：仅显示挂断，接听按钮已禁用防重复点击 -->
        <template v-else-if="state === VoiceCallState.CONNECTING">
          <v-btn
            color="error"
            icon="mdi-phone-hangup"
            size="x-large"
            round
            @click="voiceCallStore.hangupCall()"
          />
        </template>
        <!-- 接通后大窗口：挂断 / 切到小窗 -->
        <template v-else-if="state === VoiceCallState.CONNECTED">
          <v-btn
            color="error"
            icon="mdi-phone-hangup"
            size="x-large"
            round
            @click="voiceCallStore.hangupCall()"
          />
          <v-btn
            color="surface-variant"
            icon="mdi-arrow-collapse"
            size="x-large"
            round
            title="切到小窗"
            @click="voiceCallStore.minimized = true"
          />
        </template>
        <!-- 呼叫中：挂断 -->
        <template v-else>
          <v-btn
            color="error"
            icon="mdi-phone-hangup"
            size="x-large"
            round
            @click="voiceCallStore.hangupCall()"
          />
        </template>
      </div>
    </v-card>
  </v-dialog>

  <!-- 通话中：左上角小窗（可拖动，复用对话框拖拽控制器），仅在用户主动切换后显示 -->
  <v-card
    v-if="state === VoiceCallState.CONNECTED && minimized"
    :ref="setPillRef"
    class="voice-call-pill d-flex align-center pl-2 pr-1 py-1"
    elevation="8"
  >
    <v-avatar
      size="32"
      :color="colorService.getAvatarColor(peer?.uid ?? '')"
      :text="peer?.nickname?.substring(0, 1)"
      :image="peer ? resolveAvatarUrl(peer.avatar) : undefined"
      class="mr-2 flex-none"
    />
    <div class="mr-2 min-width-0">
      <div class="text-body-2 font-weight-medium text-truncate">{{ peer?.nickname || '...' }}</div>
      <div class="text-caption text-medium-emphasis d-flex align-center">
        <v-icon icon="mdi-phone-in-talk" size="12" class="mr-1" />
        通话中 {{ formattedDuration }}
      </div>
    </div>
    <v-btn
      color="surface-variant"
      icon="mdi-arrow-expand"
      size="small"
      variant="flat"
      class="mr-1 flex-none"
      title="切回大窗口"
      @click="voiceCallStore.minimized = false"
    />
    <v-btn
      :color="muted ? 'warning' : 'surface-variant'"
      :icon="muted ? 'mdi-microphone-off' : 'mdi-microphone'"
      size="small"
      variant="flat"
      class="mr-1 flex-none"
      @click="voiceCallStore.toggleMute()"
    />
    <v-btn
      color="error"
      icon="mdi-phone-hangup"
      size="small"
      class="flex-none"
      @click="voiceCallStore.hangupCall()"
    />
  </v-card>
</template>

<script setup lang="ts">
  import { useDialogController } from '@/composables/useDialogController'
  import { VoiceCallState } from '@/enums/voiceCallEnum'
  import { useVoiceCallStore } from '@/stores/voiceCallStore'
  import { resolveAvatarUrl } from '@/utils/avatarUtil'
  import colorService from '@/utils/toolUtil'
  import { storeToRefs } from 'pinia'
  import { computed, ref, watch } from 'vue'

  const voiceCallStore = useVoiceCallStore()
  const { state, peer, muted, minimized, callSeconds } = storeToRefs(voiceCallStore)

  const formattedDuration = computed(() => {
    const total = callSeconds.value
    const mm = Math.floor(total / 60)
      .toString()
      .padStart(2, '0')
    const ss = (total % 60).toString().padStart(2, '0')
    return `${mm}:${ss}`
  })

  // ===== 小窗拖动（复用对话框拖拽控制器；位置不持久化，每次通话重置回左上角） =====
  const pillRef = ref<HTMLElement | null>(null)
  function setPillRef(el: any) {
    pillRef.value = el instanceof HTMLElement ? el : el?.$el || null
  }

  const pillController = useDialogController({
    dialogRef: pillRef,
    dragHandleRef: pillRef,
    boundaryPadding: 8,
    closeOnEsc: false,
  })

  // 接通后重置回左上角
  watch(state, (s) => {
    if (s === VoiceCallState.CONNECTED) {
      pillController.resetPosition()
    }
  })
</script>

<style scoped lang="less">
  .voice-call-avatar--ringing {
    animation: voice-call-pulse 1.6s ease-in-out infinite;
  }

  .voice-call-pill {
    position: fixed;
    top: 16px;
    left: 16px;
    z-index: 1500;
    border-radius: 24px;
    cursor: move;
    user-select: none;
    touch-action: none;
  }

  .min-width-0 {
    min-width: 0;
  }

  .flex-none {
    flex: none;
  }

  @keyframes voice-call-pulse {
    0%,
    100% {
      box-shadow: 0 0 0 0 rgba(var(--v-theme-success), 0.45);
    }
    50% {
      box-shadow: 0 0 0 14px rgba(var(--v-theme-success), 0);
    }
  }
</style>
