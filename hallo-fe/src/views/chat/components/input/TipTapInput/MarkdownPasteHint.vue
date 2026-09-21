<template>
  <transition name="paste-hint">
    <div v-if="visible" class="markdown-paste-hint">
      <v-icon icon="mdi-lightbulb-on-outline" size="16" class="markdown-paste-hint-icon" />
      <span class="markdown-paste-hint-text">已按纯文本粘贴，检测到 Markdown</span>
      <v-btn
        size="small"
        variant="text"
        color="primary"
        class="markdown-paste-hint-action"
        @click="handleConvert"
      >
        转为格式
      </v-btn>
      <v-btn
        icon="mdi-close"
        size="x-small"
        variant="text"
        color="grey-darken-1"
        aria-label="关闭"
        @click="close"
      />
    </div>
  </transition>
</template>

<script setup lang="ts">
  import { onBeforeUnmount, ref } from 'vue'

  const HINT_DURATION = 6000

  const emit = defineEmits<{
    convert: []
  }>()

  const visible = ref(false)
  let timer: ReturnType<typeof setTimeout> | null = null

  const close = () => {
    visible.value = false
    if (timer) {
      clearTimeout(timer)
      timer = null
    }
  }

  const show = () => {
    visible.value = true
    if (timer) clearTimeout(timer)
    timer = setTimeout(close, HINT_DURATION)
  }

  const handleConvert = () => {
    emit('convert')
    close()
  }

  onBeforeUnmount(close)

  defineExpose({ show, close })
</script>

<style scoped>
  .markdown-paste-hint {
    display: flex;
    align-items: center;
    gap: 4px;
    margin: 0 16px 4px 0;
    padding: 2px 4px 2px 8px;
    border-radius: 6px;
    background: rgba(var(--v-theme-primary), 0.08);
    color: rgba(var(--v-theme-on-surface), 0.78);
    font-size: 12px;
  }

  .markdown-paste-hint-icon {
    flex-shrink: 0;
    color: rgb(var(--v-theme-primary));
  }

  .markdown-paste-hint-text {
    flex: 1;
    min-width: 0;
  }

  .markdown-paste-hint-action {
    flex-shrink: 0;
    padding: 0 6px;
  }

  .paste-hint-enter-active,
  .paste-hint-leave-active {
    transition: opacity 0.15s ease;
  }

  .paste-hint-enter-from,
  .paste-hint-leave-to {
    opacity: 0;
  }
</style>
