<template>
  <!-- 轻量级消息提示：非阻断，不遮罩 -->
  <v-snackbar
    v-model="visible"
    :timeout="timeout"
    location="top"
    multi-line
    rounded="lg"
    elevation="0"
    :color="undefined"
    class="toast-snackbar"
    :class="`toast-snackbar--${type}`"
    @update:model-value="onVisibleChange"
  >
    <div class="toast-content">
      <v-progress-circular
        v-if="type === 'loading'"
        indeterminate
        size="20"
        width="2"
        class="toast-icon"
      />
      <v-icon v-else :icon="icon" size="22" class="toast-icon" />
      <span class="toast-message">{{ message }}</span>
    </div>
    <template v-if="type !== 'loading'" #actions>
      <button type="button" class="toast-action" aria-label="关闭" title="关闭" @click="close">
        <v-icon icon="mdi-close" size="16" />
      </button>
    </template>
  </v-snackbar>
</template>

<script setup lang="ts">
  import { computed, ref } from 'vue'

  const props = defineProps<{
    id: string
    message: string
    type: 'success' | 'error' | 'info' | 'warning' | 'loading'
    /** 自动关闭毫秒；loading 默认不自动关闭 */
    duration?: number
    onClose: (id: string) => void
  }>()

  const visible = ref(true)

  const icon = computed(() => {
    switch (props.type) {
      case 'success':
        return 'mdi-check-circle'
      case 'error':
        return 'mdi-close-circle'
      case 'warning':
        return 'mdi-alert-circle'
      case 'info':
        return 'mdi-information'
      default:
        return 'mdi-information'
    }
  })

  const timeout = computed(() => {
    if (props.type === 'loading') {
      return props.duration ?? -1
    }
    if (props.type === 'error') {
      return props.duration ?? 5000
    }
    return props.duration ?? 3000
  })

  const close = () => {
    visible.value = false
  }

  const onVisibleChange = (val: boolean) => {
    if (!val) {
      props.onClose(props.id)
    }
  }
</script>

<style scoped>
  .toast-snackbar :deep(.v-snackbar__wrapper) {
    min-width: 320px;
    max-width: min(560px, 92vw);
    padding: 10px 14px;
    border-radius: 4px !important;
    box-shadow: none !important;
  }

  .toast-snackbar :deep(.v-snackbar__content) {
    padding: 0;
  }

  .toast-snackbar :deep(.v-snackbar__actions) {
    margin: 0 0 0 8px;
    align-self: center;
  }

  .toast-content {
    display: flex;
    align-items: flex-start;
    gap: 10px;
    line-height: 1.5;
  }

  .toast-icon {
    flex-shrink: 0;
    margin-top: 1px;
  }

  .toast-message {
    flex: 1;
    font-size: 14px;
    word-break: break-word;
  }

  .toast-action {
    display: inline-flex;
    align-items: center;
    justify-content: center;
    width: 22px;
    height: 22px;
    padding: 0;
    border: none;
    border-radius: 2px;
    background: transparent;
    cursor: pointer;
    opacity: 0.55;
    transition: opacity 0.15s ease, background 0.15s ease;
  }

  .toast-action:hover {
    opacity: 1;
  }

  /* success：浅绿底 + 绿图标 + 深色字 */
  .toast-snackbar--success :deep(.v-snackbar__wrapper) {
    background: #f0f9eb !important;
    color: #67c23a !important;
  }

  .toast-snackbar--success .toast-message {
    color: #529b2e;
  }

  .toast-snackbar--success .toast-action {
    color: #67c23a;
  }

  .toast-snackbar--success .toast-action:hover {
    background: rgba(103, 194, 58, 0.12);
  }

  /* info：实心蓝底 + 白字白图标 */
  .toast-snackbar--info :deep(.v-snackbar__wrapper) {
    background: #409eff !important;
    color: #fff !important;
  }

  .toast-snackbar--info .toast-message,
  .toast-snackbar--info .toast-action {
    color: #fff;
  }

  .toast-snackbar--info .toast-action:hover {
    background: rgba(255, 255, 255, 0.18);
  }

  /* warning：浅黄底 + 橙图标 + 深色字 */
  .toast-snackbar--warning :deep(.v-snackbar__wrapper) {
    background: #fdf6ec !important;
    color: #e6a23c !important;
  }

  .toast-snackbar--warning .toast-message {
    color: #b88230;
  }

  .toast-snackbar--warning .toast-action {
    color: #e6a23c;
  }

  .toast-snackbar--warning .toast-action:hover {
    background: rgba(230, 162, 60, 0.12);
  }

  /* error：浅红底 + 红图标 + 深色字 */
  .toast-snackbar--error :deep(.v-snackbar__wrapper) {
    background: #fef0f0 !important;
    color: #f56c6c !important;
  }

  .toast-snackbar--error .toast-message {
    color: #c45656;
  }

  .toast-snackbar--error .toast-action {
    color: #f56c6c;
  }

  .toast-snackbar--error .toast-action:hover {
    background: rgba(245, 108, 108, 0.12);
  }

  /* loading：深灰底 */
  .toast-snackbar--loading :deep(.v-snackbar__wrapper) {
    background: #303133 !important;
    color: #fff !important;
  }

  .toast-snackbar--loading .toast-message {
    color: #fff;
  }
</style>
