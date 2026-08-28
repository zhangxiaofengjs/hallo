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
        <v-btn color="error" icon="mdi-close" size="x-large" round @click="screenShareStore.rejectShare()" />
        <v-btn color="success" icon="mdi-monitor-share" size="x-large" round @click="screenShareStore.acceptShare()" />
      </div>
    </v-card>
  </v-dialog>

  <!-- 进行中大窗口：分享方或观看方 -->
  <v-dialog
    :model-value="
      state === ScreenShareState.OUTGOING ||
      state === ScreenShareState.CONNECTING ||
      (state === ScreenShareState.CONNECTED && !isSharer) ||
      (state === ScreenShareState.CONNECTED && isSharer)
    "
    persistent
    max-width="720"
    :close-on-content-click="false"
  >
    <v-card class="screen-share-body">
      <!-- 分享方：本地预览 -->
      <template v-if="isSharer">
        <div class="screen-share-preview-wrap">
          <video
            ref="localPreviewRef"
            autoplay
            muted
            playsinline
            class="screen-share-video"
          ></video>
          <div class="screen-share-badge">正在共享</div>
        </div>
        <div class="screen-share-actions">
          <template v-if="state === ScreenShareState.OUTGOING">
            <v-icon icon="mdi-loading" spin class="mr-2" /> 等待对方接受...
          </template>
          <template v-else-if="state === ScreenShareState.CONNECTING">
            <v-icon icon="mdi-loading" spin class="mr-2" /> 正在建立连接...
          </template>
          <template v-else>
            <v-btn
              :color="paused ? 'warning' : 'default'"
              :icon="paused ? 'mdi-play' : 'mdi-pause'"
              @click="screenShareStore.togglePause()"
              title="暂停/继续"
            />
            <v-btn icon="mdi-monitor-edit" @click="screenShareStore.switchSource()" title="切换来源" />
            <v-btn color="error" icon="mdi-stop" @click="screenShareStore.hangupShare()" title="停止分享" />
          </template>
        </div>
      </template>

      <!-- 观看方：远端画面 -->
      <template v-else>
        <div class="screen-share-preview-wrap">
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
          <v-btn icon="mdi-fullscreen" @click="toggleFullscreen" title="最大化" />
          <v-btn color="error" icon="mdi-close" @click="screenShareStore.hangupShare()" title="退出观看" />
        </div>
      </template>
    </v-card>
  </v-dialog>
</template>

<script setup lang="ts">
  import { ScreenShareState } from '@/enums/screenShareEnum'
  import { useScreenShareStore } from '@/stores/screenShareStore'
  import { resolveAvatarUrl } from '@/utils/avatarUtil'
  import colorService from '@/utils/toolUtil'
  import { storeToRefs } from 'pinia'
  import { nextTick, ref, watch } from 'vue'

  const screenShareStore = useScreenShareStore()
  const { state, peer, isSharer, paused, localStream } = storeToRefs(screenShareStore)

  const localPreviewRef = ref<HTMLVideoElement | null>(null)
  const remoteVideoRef = ref<HTMLVideoElement | null>(null)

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

  .screen-share-body {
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
</style>