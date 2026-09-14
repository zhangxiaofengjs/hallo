<template>
  <!-- 观看端：收到分享邀请（接受/拒绝） -->
  <v-dialog
    :model-value="state === ScreenShareState.INCOMING"
    persistent
    max-width="320"
    :close-on-content-click="false"
  >
    <v-card class="screen-share-card d-flex flex-column align-center pa-6">
      <v-avatar
        size="72"
        :color="colorService.getAvatarColor(peer?.uid ?? '')"
        :text="peer?.nickname?.substring(0, 1)"
        :image="peer ? resolveAvatarUrl(peer.avatar) : undefined"
        class="mb-3"
      />
      <div class="text-h6 font-weight-medium">{{ peer?.nickname || '...' }}</div>
      <div class="text-body-1 text-medium-emphasis mt-1">想分享屏幕给你观看</div>
      <div class="d-flex align-center justify-center ga-6 mt-6">
        <v-btn color="error" icon="mdi-close" size="x-large" round :disabled="accepting" @click="screenShareStore.rejectShare()" />
        <v-btn color="success" icon="mdi-monitor-share" size="x-large" round :disabled="accepting" :loading="accepting" @click="onAccept" />
      </div>
    </v-card>
  </v-dialog>

  <!-- 分享方：左上角小窗（非模态，不影响聊天操作） -->
  <div
    v-if="
      isSharer &&
      (state === ScreenShareState.OUTGOING ||
        state === ScreenShareState.CONNECTING ||
        state === ScreenShareState.CONNECTED)
    "
    :ref="setPipRef"
    class="screen-share-pip"
  >
    <div class="screen-share-pip-video-wrap">
      <video
        ref="localPreviewRef"
        autoplay
        muted
        playsinline
        class="screen-share-pip-video"
      ></video>
      <div class="screen-share-badge">正在共享</div>
    </div>
    <div class="screen-share-pip-actions">
      <template v-if="state === ScreenShareState.OUTGOING">
        <v-icon icon="mdi-loading" size="small" spin class="mr-1" /> 等待对方接受...
      </template>
      <template v-else-if="state === ScreenShareState.CONNECTING">
        <v-icon icon="mdi-loading" size="small" spin class="mr-1" /> 正在建立连接...
      </template>
      <template v-else>
        <v-btn
          :color="paused ? 'warning' : 'default'"
          :icon="paused ? 'mdi-play' : 'mdi-pause'"
          size="small"
          variant="text"
          @click="screenShareStore.togglePause()"
          title="暂停/继续"
        />
        <v-btn
          icon="mdi-monitor-edit"
          size="small"
          variant="text"
          @click="screenShareStore.switchSource()"
          title="切换来源"
        />
        <v-btn
          color="error"
          icon="mdi-stop"
          size="small"
          variant="text"
          @click="screenShareStore.hangupShare()"
          title="停止分享"
        />
      </template>
    </div>
  </div>

  <!-- 观看方：进行中窗口（非模态浮窗、可拖动；可最大化到浏览器窗口大小） -->
  <div
    v-if="
      !isSharer &&
      (state === ScreenShareState.CONNECTING || state === ScreenShareState.CONNECTED)
    "
    class="screen-share-viewer"
    :class="{ 'screen-share-viewer-maximized': maximized }"
  >
    <div
      class="screen-share-viewer-card"
      :ref="maximized ? undefined : setViewerDialogRef"
    >
      <div
        class="screen-share-preview-wrap"
        :ref="maximized ? undefined : setViewerHandleRef"
      >
        <video
          ref="remoteVideoRef"
          autoplay
          playsinline
          class="screen-share-video"
        ></video>
        <div v-if="state === ScreenShareState.CONNECTING" class="screen-share-badge">
          <v-icon icon="mdi-loading" spin class="mr-1" /> 等待画面...
        </div>
      </div>
      <div class="screen-share-actions">
        <span class="screen-share-peer">{{ peer?.nickname || '...' }} 的屏幕</span>
        <v-btn
          :icon="maximized ? 'mdi-window-restore' : 'mdi-window-maximize'"
          :title="maximized ? '还原' : '最大化'"
          @click="maximized = !maximized"
        />
        <v-btn icon="mdi-fullscreen" @click="toggleFullscreen" title="浏览器全屏" />
        <v-btn color="error" icon="mdi-close" @click="screenShareStore.hangupShare()" title="退出观看" />
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
  import { useDialogController } from '@/composables/useDialogController'
  import { ScreenShareState } from '@/enums/screenShareEnum'
  import { useScreenShareStore } from '@/stores/screenShareStore'
  import { resolveAvatarUrl } from '@/utils/avatarUtil'
  import colorService from '@/utils/toolUtil'
  import { storeToRefs } from 'pinia'
  import { nextTick, ref, watch } from 'vue'

  const screenShareStore = useScreenShareStore()
  const { state, peer, isSharer, paused, localStream } = storeToRefs(screenShareStore)

  const accepting = ref(false)
  const onAccept = async () => {
    accepting.value = true
    try {
      await screenShareStore.acceptShare()
    } finally {
      accepting.value = false
    }
  }

  const localPreviewRef = ref<HTMLVideoElement | null>(null)
  const remoteVideoRef = ref<HTMLVideoElement | null>(null)
  const pipRef = ref<HTMLElement | null>(null)
  function setPipRef(el: any) {
    pipRef.value = el instanceof HTMLElement ? el : el?.$el || null
  }

  // 分享方小窗：可拖拽（复用对话框拖拽控制器，基于中性位置约束在视口内，不影响聊天操作）
  useDialogController({
    dialogRef: pipRef,
    dragHandleRef: pipRef,
    closeOnEsc: false,
  })

  // 观看方大窗口：可拖动（非最大化时），最大化时取消拖拽绑定
  const maximized = ref(false)
  const viewerDialogRef = ref<HTMLElement | null>(null)
  const viewerHandleRef = ref<HTMLElement | null>(null)
  function setViewerDialogRef(el: any) {
    viewerDialogRef.value = el instanceof HTMLElement ? el : el?.$el || null
  }
  function setViewerHandleRef(el: any) {
    viewerHandleRef.value = el instanceof HTMLElement ? el : el?.$el || null
  }

  useDialogController({
    dialogRef: viewerDialogRef,
    dragHandleRef: viewerHandleRef,
    closeOnEsc: false,
  })

  // 观看会话结束时复位最大化
  watch([state, isSharer], () => {
    const watching =
      !isSharer.value &&
      (state.value === ScreenShareState.CONNECTING || state.value === ScreenShareState.CONNECTED)
    if (!watching) maximized.value = false
  })

  // 分享方本地预览绑定
  watch(
    [localStream, localPreviewRef],
    () => {
      const el = localPreviewRef.value
      const stream = localStream.value
      if (el && stream) {
        el.srcObject = stream
        el.play().catch(() => {})
      }
    },
    { flush: 'post' }
  )

  // 观看方：注册远端渲染元素（ontrack 在 setRemoteDescription 时即触发，元素需在 CONNECTING 就挂上，避免错过 track）
  watch(
    [state, remoteVideoRef],
    async () => {
      if ((state.value === ScreenShareState.CONNECTING || state.value === ScreenShareState.CONNECTED) && !isSharer.value) {
        await nextTick()
        const el = remoteVideoRef.value
        if (el) {
          screenShareStore.attachRemoteVideoElement(el)
        }
      }
    },
    { flush: 'post' }
  )

  // 最大化（全屏）
  const toggleFullscreen = () => {
    const el = remoteVideoRef.value
    if (!el) return
    if (document.fullscreenElement) {
      document.exitFullscreen().catch(() => {})
    } else {
      el.requestFullscreen().catch(() => {})
    }
  }
</script>

<style scoped lang="less">
  .screen-share-card {
    :deep(.v-card-actions) {
      justify-content: center;
    }
  }

  // ===== 观看方：非模态浮窗（外层铺满视口但不拦截点击，仅浮窗自身接收事件） =====
  .screen-share-viewer {
    position: fixed;
    inset: 0;
    display: flex;
    align-items: center;
    justify-content: center;
    pointer-events: none;
    z-index: 2400;
  }

  .screen-share-viewer-card {
    pointer-events: auto;
    width: 720px;
    max-width: calc(100vw - 24px);
    background: rgb(var(--v-theme-surface));
    border: 1px solid rgba(var(--v-theme-on-surface), 0.12);
    border-radius: 10px;
    box-shadow: 0 6px 24px rgba(0, 0, 0, 0.28);
    overflow: hidden;
    display: flex;
    flex-direction: column;
    padding: 12px;
  }

  .screen-share-preview-wrap {
    position: relative;
    background: #000;
    border-radius: 8px;
    overflow: hidden;
  }

  .screen-share-video {
    width: 100%;
    max-height: 68vh;
    object-fit: contain;
    display: block;
  }

  .screen-share-badge {
    position: absolute;
    left: 8px;
    top: 8px;
    display: flex;
    align-items: center;
    color: #fff;
    background: rgba(0, 0, 0, 0.55);
    border-radius: 12px;
    padding: 2px 10px;
    font-size: 12px;
  }

  .screen-share-actions {
    display: flex;
    align-items: center;
    justify-content: center;
    gap: 12px;
    padding-top: 12px;
  }

  .screen-share-peer {
    color: rgba(0, 0, 0, 0.6);
  }

  // ===== 观看方：最大化到浏览器窗口大小 =====
  .screen-share-viewer-maximized {
    padding: 0;
  }

  .screen-share-viewer-maximized .screen-share-viewer-card {
    width: 100vw;
    height: 100vh;
    max-width: none;
    padding: 0;
    border-radius: 0;
    transform: none !important;
  }

  .screen-share-viewer-maximized .screen-share-preview-wrap {
    flex: 1 1 auto;
    min-height: 0;
    border-radius: 0;
  }

  .screen-share-viewer-maximized .screen-share-video {
    height: 100%;
    max-height: none;
    object-fit: contain;
  }

  .screen-share-viewer-maximized .screen-share-actions {
    flex-shrink: 0;
    padding: 12px;
  }

  // ===== 分享方左上角小窗（非模态，固定定位，不影响聊天操作） =====
  .screen-share-pip {
    position: fixed;
    top: 16px;
    left: 16px;
    width: 250px;
    z-index: 3000;
    background: rgb(var(--v-theme-surface));
    border: 1px solid rgba(var(--v-theme-on-surface), 0.12);
    border-radius: 10px;
    box-shadow: 0 6px 24px rgba(0, 0, 0, 0.28);
    overflow: hidden;
  }

  .screen-share-pip-video-wrap {
    position: relative;
    background: #000;
  }

  .screen-share-pip-video {
    width: 100%;
    aspect-ratio: 16 / 9;
    object-fit: contain;
    display: block;
  }

  .screen-share-pip-actions {
    display: flex;
    align-items: center;
    justify-content: center;
    gap: 4px;
    padding: 6px 8px;
    font-size: 12px;
    color: rgba(var(--v-theme-on-surface), 0.7);
  }
</style>