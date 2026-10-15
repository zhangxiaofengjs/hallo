<!--
  CopyToClipboardButton — 复制文本到剪贴板的图标按钮。

  点击后把 value 写入剪贴板，并临时把图标切换为「已复制」。

  Props:
    value  要复制的文本（必填）

  Events:
    copied  复制成功
    error   复制失败

  用法:
    <CopyToClipboardButton :value="user.mail" class="ml-1" @copied="onCopied" />
-->
<template>
  <v-btn
    :icon="copied ? 'mdi-check' : 'mdi-content-copy'"
    :color="copied ? 'success' : 'primary'"
    :title="copied ? '已复制' : '复制'"
    :disabled="!value"
    density="compact"
    variant="plain"
    size="x-small"
    @click.stop="handleCopy"
  />
</template>

<script setup lang="ts">
  import { writeClipboardText } from '@/utils/copyUtil'
  import { onUnmounted, ref } from 'vue'

  interface Props {
    value: string
  }

  const props = defineProps<Props>()

  const emit = defineEmits<{
    copied: []
    error: []
  }>()

  const COPIED_DURATION = 1200

  const copied = ref(false)
  let timer: ReturnType<typeof setTimeout> | null = null

  async function handleCopy() {
    if (!props.value) return
    const ok = await writeClipboardText(props.value)
    if (!ok) {
      emit('error')
      return
    }
    copied.value = true
    emit('copied')
    if (timer) clearTimeout(timer)
    timer = setTimeout(() => {
      copied.value = false
      timer = null
    }, COPIED_DURATION)
  }

  onUnmounted(() => {
    if (timer) clearTimeout(timer)
  })
</script>
