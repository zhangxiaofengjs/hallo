<template>
  <div class="long-text-hint">
    <v-icon icon="mdi-file-document-outline" size="17" class="hint-icon" />
    <div class="hint-copy">
      <div class="hint-title">{{ title }}</div>
      <div class="hint-detail">{{ detail }}</div>
    </div>
    <v-btn
      v-if="canConvert"
      size="small"
      variant="tonal"
      color="primary"
      class="hint-action"
      :loading="converting"
      :disabled="converting"
      @click="$emit('convert')"
    >
      转为文件发送
    </v-btn>
    <v-btn
      v-if="dismissible"
      icon="mdi-close"
      size="x-small"
      variant="text"
      color="grey-darken-1"
      aria-label="关闭提示"
      :disabled="converting"
      @click="$emit('dismiss')"
    />
  </div>
</template>

<script setup lang="ts">
  import { computed } from 'vue'

  const props = defineProps<{
    count: number
    max: number
    oversizePaste?: boolean
    reachedLimit: boolean
    hasInlineMedia: boolean
    converting: boolean
    dismissible: boolean
  }>()

  defineEmits<{
    convert: []
    dismiss: []
  }>()

  const title = computed(() => {
    if (props.oversizePaste) return '粘贴内容超出字数上限'
    if (props.reachedLimit) return `已达到 ${props.max.toLocaleString()} 字上限`
    return `已输入 ${props.count.toLocaleString()} / ${props.max.toLocaleString()} 字`
  })

  const detail = computed(() => {
    if (props.oversizePaste && props.hasInlineMedia) {
      return '内容已超限且含图片或文件，请先调整草稿'
    }
    if (props.oversizePaste)
      return `完整内容约 ${props.count.toLocaleString()} 字，可转为文本文件发送`
    if (props.hasInlineMedia) return '当前内容含图片或文件，暂不支持整体转为文本'
    if (props.reachedLimit) return '继续输入会被阻止，可转为文本文件发送'
    return '内容较长，可转为 UTF-8 文本文件发送'
  })

  const canConvert = computed(() => !props.hasInlineMedia)
</script>

<style scoped>
  .long-text-hint {
    display: flex;
    align-items: center;
    gap: 8px;
    margin: 0 0 6px;
    padding: 7px 8px 7px 10px;
    border: 1px solid rgba(var(--v-theme-primary), 0.2);
    border-radius: 8px;
    background: rgba(var(--v-theme-primary), 0.06);
  }

  .hint-icon {
    flex-shrink: 0;
    color: rgb(var(--v-theme-primary));
  }

  .hint-copy {
    flex: 1;
    min-width: 0;
  }

  .hint-title {
    font-size: 12px;
    font-weight: 600;
    line-height: 1.4;
  }

  .hint-detail {
    margin-top: 1px;
    font-size: 11px;
    line-height: 1.35;
    color: rgba(var(--v-theme-on-surface), 0.62);
  }

  .hint-action {
    flex-shrink: 0;
  }
</style>
