<template>
  <!-- 确认/取消类弹窗 -->
  <v-dialog max-width="400" persistent no-click-animation :teleport="false" v-model="visible">
    <!-- :model-value="modelValue"  @update:modelValue="newVal => emit('update:modelValue', newVal)" -->
    <v-card>
      <v-card-title class="text-subtitle-1 font-weight-bold">{{ title }}</v-card-title>
      <v-divider></v-divider>
      <v-card-text class="text-body-2">
        <template v-if="copyText">
          <div class="copy-line">
            <span>{{ message }}</span>
            <span class="copy-value">{{ copyText }}</span>
            <v-btn
              :icon="copied ? 'mdi-check' : 'mdi-content-copy'"
              density="compact"
              size="x-small"
              variant="plain"
              :color="copied ? 'success' : 'grey-lighten-1'"
              :title="copied ? '已复制' : '复制密码'"
              @click="handleCopy"
            />
          </div>
        </template>
        <template v-else>
          {{ message }}
        </template>
      </v-card-text>

      <v-card-actions>
        <v-spacer />
        <v-btn v-if="!hideCancel" color="grey" variant="flat" size="small" @click="handleCancel">取消</v-btn>
        <v-btn color="primary" variant="flat" size="small" @click="handleConfirm">{{ confirmText || 'OK' }}</v-btn>
      </v-card-actions>
    </v-card>
  </v-dialog>
</template>

<script setup lang="ts">
  import { ref } from 'vue'
  import { useToast } from '@/composables/useToast'
  interface Props {
    title: string
    message?: string
    onCancel: () => void
    onConfirm: () => void
    /** 隐藏取消按钮（仅确认场景） */
    hideCancel?: boolean
    /** 确认按钮文案 */
    confirmText?: string
    /** 需要提供复制按钮的内容（如新密码） */
    copyText?: string
  }

  const props = withDefaults(defineProps<Props>(), {})
  const visible = ref(true)
  const copied = ref(false)
  const toast = useToast()

  const handleCopy = async (event?: MouseEvent) => {
    if (!props.copyText) return

    const markCopied = () => {
      copied.value = true
      window.setTimeout(() => {
        copied.value = false
      }, 2000)
    }

    // 1. 优先 Clipboard API（安全上下文：localhost / https）
    if (navigator.clipboard?.writeText) {
      try {
        await navigator.clipboard.writeText(props.copyText)
        markCopied()
        toast.success('密码已复制')
        return
      } catch {
        /* 回退到 execCommand */
      }
    }

    // 2. 非安全上下文：execCommand 兜底，textarea 插入 dialog 内避免 Vuetify focus trap 抢焦点
    const textarea = document.createElement('textarea')
    textarea.value = props.copyText
    textarea.setAttribute('readonly', '')
    textarea.style.position = 'fixed'
    textarea.style.left = '-9999px'
    textarea.style.top = '-9999px'
    const container = (event?.target as HTMLElement)?.closest('.v-card') || document.body
    container.appendChild(textarea)
    textarea.select()
    const ok = document.execCommand('copy')
    textarea.remove()

    if (ok) {
      markCopied()
      toast.success('密码已复制')
      return
    }

    // 3. 兜底失败：提示手动复制
    toast.error('复制失败，请手动复制')
  }

  const handleCancel = () => {
    props.onCancel()
    visible.value = false
  }

  const handleConfirm = () => {
    props.onConfirm()
    visible.value = false
  }
</script>

<style scoped>
  .copy-line {
    display: flex;
    align-items: center;
    gap: 6px;
  }

  .copy-value {
    font-family: 'Consolas', 'Monaco', monospace;
    font-size: 14px;
    letter-spacing: 0.5px;
    color: #303133;
    user-select: text;
  }
</style>
