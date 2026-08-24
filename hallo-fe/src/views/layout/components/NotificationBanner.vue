<template>
  <div v-if="visible" class="notification-banner">
    <div class="notification-banner-inner">
      <div class="notification-icon-box">
        <v-icon icon="mdi-bell" size="16" />
      </div>
      <span class="notification-text">
        <template v-if="!enableFailed">Hallo 需要开启通知的允许。</template>
        <template v-else>通知权限被拒绝，请在浏览器设置中手动允许通知。</template>
      </span>
      <v-btn
        v-if="!enableFailed"
        color="#f9a825"
        variant="tonal"
        size="x-small"
        class="notification-enable-btn"
        @click="enable"
      >
        启用通知
      </v-btn>
      <v-btn
        class="notification-close-btn"
        icon="mdi-close"
        size="x-small"
        variant="plain"
        density="compact"
        @click="dismiss"
      />
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref, onMounted } from 'vue'
import notificationUtil from '@/utils/notificationUtil'

const visible = ref(false)

onMounted(() => {
  visible.value = Notification.permission === 'default'
})

const enableFailed = ref(false)

const enable = async () => {
  const granted = await notificationUtil.requestPermission()
  if (granted) {
    visible.value = false
  } else {
    enableFailed.value = true
  }
}

const dismiss = () => {
  visible.value = false
}
</script>

<style scoped>
.notification-banner {
  padding: 0 12px;
  background: #fff8e1;
  border-bottom: 1px solid rgba(249, 168, 37, 0.12);
  box-shadow: 0 1px 4px rgba(249, 168, 37, 0.06);
}

.notification-banner-inner {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 0;
  padding: 8px 32px 8px 0;
  min-height: 40px;
  position: relative;
}

.notification-icon-box {
  display: flex;
  align-items: center;
  justify-content: center;
  width: 26px;
  height: 26px;
  border-radius: 8px;
  background: rgba(249, 168, 37, 0.12);
  color: #f9a825;
  flex-shrink: 0;
  margin-right: 8px;
}

.notification-text {
  font-size: 14px;
  color: #6d4c00;
  line-height: 1.4;
  user-select: none;
}

.notification-enable-btn {
  flex-shrink: 0;
  font-weight: bold;
  font-size: 13px;
  height: 26px;
}

.notification-close-btn {
  position: absolute;
  right: 4px;
  top: 50%;
  transform: translateY(-50%);
  opacity: 0.45;
  transition: opacity 0.15s;
}

.notification-close-btn:hover {
  opacity: 0.8;
}

/* 黑天模式：琥珀浅底横幅改暗色，保证可读 */
.v-theme--dark .notification-banner {
  background: rgba(249, 168, 37, 0.08);
  border-bottom: 1px solid rgba(249, 168, 37, 0.2);
}
.v-theme--dark .notification-text {
  color: #ffd54f;
}
</style>
