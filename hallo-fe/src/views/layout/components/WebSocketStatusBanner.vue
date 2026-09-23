<template>
  <div v-if="visible" class="ws-status-banner">
    <div class="ws-status-banner-inner">
      <v-icon icon="mdi-wifi-off" size="16" class="ws-status-icon" />
      <span v-if="reconnecting" class="ws-status-text">和服务器断开连接，正在重连…</span>
      <span v-else class="ws-status-text">
        和服务器断开连接，
        <a href="javascript:void(0)" class="ws-reconnect-link" @click="handleReconnect">点击重连</a>
      </span>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import { ConnectionStatus } from '@/enums/websocketEnum'
import { useWebSocketStore } from '@/stores/websocketStore'

const websocketStore = useWebSocketStore()

const reconnecting = computed(() => websocketStore.reconnectState === 'reconnecting')

// 已登录但未连接，且处于自动重连 / 等待手动重连阶段时才展示；
// 纯登录未连接（idle）与正常连接状态不打扰用户
const visible = computed(
  () =>
    !!websocketStore.user &&
    websocketStore.connectionStatus !== ConnectionStatus.CONNECTED &&
    websocketStore.reconnectState !== 'idle'
)

const handleReconnect = () => {
  websocketStore.reconnect()
}
</script>

<style scoped>
.ws-status-banner {
  padding: 0 12px;
  background: #ffebee;
  border-bottom: 1px solid rgba(211, 47, 47, 0.12);
  box-shadow: 0 1px 4px rgba(211, 47, 47, 0.06);
}

.ws-status-banner-inner {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 8px;
  padding: 8px 0;
  min-height: 40px;
}

.ws-status-icon {
  color: #d32f2f;
  flex-shrink: 0;
}

.ws-status-text {
  font-size: 14px;
  color: #b71c1c;
  line-height: 1.4;
  user-select: none;
}

.ws-reconnect-link {
  color: #d32f2f;
  font-weight: bold;
  text-decoration: underline;
  cursor: pointer;
}

.ws-reconnect-link:hover {
  opacity: 0.8;
}

/* 黑天模式：红色浅底横幅改暗色，保证可读 */
.v-theme--dark .ws-status-banner {
  background: rgba(211, 47, 47, 0.08);
  border-bottom: 1px solid rgba(211, 47, 47, 0.2);
}

.v-theme--dark .ws-status-text {
  color: #ef9a9a;
}

.v-theme--dark .ws-reconnect-link {
  color: #ef5350;
}
</style>