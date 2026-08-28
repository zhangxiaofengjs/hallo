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

  <!-- 通话中：左上角小窗（可拖动），仅在用户主动切换后显示 -->
  <v-card
    v-if="state === VoiceCallState.CONNECTED && minimized"
    ref="pillRef"
    class="voice-call-pill d-flex align-center pl-2 pr-1 py-1"
    :style="{ left: `${pillPos.x}px`, top: `${pillPos.y}px` }"
    elevation="8"
    @pointerdown="onPillPointerDown"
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

  // ===== 小窗拖动（位置不持久化，每次通话重置回左上角） =====
  const pillRef = ref<{ $el: HTMLElement } | null>(null)
  const pillPos = ref({ x: 16, y: 16 })
  const PILL_MARGIN = 8

  let dragStart: { px: number; py: number; ox: number; oy: number; w: number; h: number } | null =
    null

  const clampPillPos = (x: number, y: number, w: number, h: number) => ({
    x: Math.min(Math.max(x, PILL_MARGIN), window.innerWidth - w - PILL_MARGIN),
    y: Math.min(Math.max(y, PILL_MARGIN), window.innerHeight - h - PILL_MARGIN),
  })

  const onPillPointerDown = (e: PointerEvent) => {
    // 按钮区域不触发拖动，保证静音/挂断点击正常
    if ((e.target as HTMLElement).closest('button')) return
    const el = pillRef.value?.$el
    if (!el) return
    e.preventDefault()
    const rect = el.getBoundingClientRect()
    dragStart = {
      px: e.clientX,
      py: e.clientY,
      ox: pillPos.value.x,
      oy: pillPos.value.y,
      w: rect.width,
      h: rect.height,
    }
    // 捕获指针：拖出窗口/元素范围仍持续收到 move/up 事件
    try {
      el.setPointerCapture(e.pointerId)
    } catch {
      // 部分环境对无效 pointerId 抛错，忽略即可（window 监听兜底）
    }
    window.addEventListener('pointermove', onPillPointerMove)
    window.addEventListener('pointerup', onPillPointerUp)
    window.addEventListener('pointercancel', onPillPointerUp)
  }

  // TODO 使用共通的类还进行拖拽
  const onPillPointerMove = (e: PointerEvent) => {
    if (!dragStart) return
    pillPos.value = clampPillPos(
      dragStart.ox + (e.clientX - dragStart.px),
      dragStart.oy + (e.clientY - dragStart.py),
      dragStart.w,
      dragStart.h
    )
  }

  const onPillPointerUp = () => {
    dragStart = null
    window.removeEventListener('pointermove', onPillPointerMove)
    window.removeEventListener('pointerup', onPillPointerUp)
    window.removeEventListener('pointercancel', onPillPointerUp)
  }

  watch(state, (s) => {
    if (s === VoiceCallState.CONNECTED) {
      pillPos.value = { x: 16, y: 16 }
    }
  })
</script>

<style scoped lang="less">
  .voice-call-avatar--ringing {
    animation: voice-call-pulse 1.6s ease-in-out infinite;
  }

  .voice-call-pill {
    position: fixed;
    z-index: 1500;
    border-radius: 24px;
    cursor: grab;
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
