<template>
  <v-dialog v-model="visible" max-width="500" persistent>
    <v-card :ref="setDialogCardRef">
      <v-card-title :ref="setTitleRef" class="font-weight-bold" style="cursor: move; user-select: none;">
        {{ title }}
      </v-card-title>
      <v-divider />
      <v-card-text class="pt-4 pb-2">
        <v-textarea
          ref="textareaRef"
          v-model="content"
          variant="outlined"
          placeholder="请输入公告内容..."
          hide-details
          rows="10"
          class="create-textarea"
        />
      </v-card-text>
      <v-divider />
      <v-card-actions>
        <v-spacer />
        <v-btn color="grey" variant="flat" size="small" @click="handleCancel">
          取消
        </v-btn>
        <v-btn color="primary" variant="flat" size="small" @click="handleConfirm" class="ml-2">
          {{ confirmLabel }}
        </v-btn>
      </v-card-actions>
    </v-card>
  </v-dialog>
</template>

<script lang="ts" setup>
import { ref, watch, nextTick } from 'vue'
import { useDialogController } from '@/composables/useDialogController'

const props = withDefaults(defineProps<{
  modelValue: boolean
  initialContent?: string
  title?: string
  confirmLabel?: string
}>(), {
  initialContent: '',
  title: '新建群公告',
  confirmLabel: '发布',
})

const emit = defineEmits<{
  'update:modelValue': [value: boolean]
  confirm: [content: string]
}>()

const visible = ref(false)
watch(() => props.modelValue, (val) => {
  visible.value = val
  if (val) {
    content.value = props.initialContent
    nextTick(() => {
      textareaRef.value?.focus()
    })
  }
})
watch(visible, (val) => { emit('update:modelValue', val) })

// 可拖拽对话框
const dialogCardRef = ref<HTMLElement | null>(null)
const titleRef = ref<HTMLElement | null>(null)
function setDialogCardRef(el: any) { dialogCardRef.value = el instanceof HTMLElement ? el : el?.$el || null }
function setTitleRef(el: any) { titleRef.value = el instanceof HTMLElement ? el : el?.$el || null }
const content = ref('')
const textareaRef = ref()

const handleConfirm = () => {
  if (content.value.trim()) {
    emit('confirm', content.value.trim())
    visible.value = false
  }
}

const handleCancel = () => {
  visible.value = false
}

useDialogController({
  dialogRef: dialogCardRef,
  dragHandleRef: titleRef,
  onClose: handleCancel,
  onConfirm: handleConfirm,
})
</script>

<style scoped>
.create-textarea :deep(textarea) {
  max-height: 400px;
}
</style>
