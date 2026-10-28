<template>
  <v-dialog v-model="visible" max-width="480" persistent>
    <v-card :ref="setDialogCardRef">
      <v-card-title
        :ref="setTitleRef"
        class="font-weight-bold justify-center"
        style="cursor: move; user-select: none"
      >
        发起群签到
      </v-card-title>
      <v-divider />
      <v-card-text class="pt-4">
        <div class="checkin-field">
          <div class="checkin-field-label">
            标题
            <span class="checkin-field-required">*</span>
          </div>
          <v-text-field
            v-model="title"
            variant="outlined"
            density="compact"
            placeholder="如：XXX任务签到"
            maxlength="100"
            hide-details="auto"
          />
        </div>
        <div class="checkin-field">
          <div class="checkin-field-label">说明（选填）</div>
          <v-textarea
            v-model="description"
            variant="outlined"
            density="compact"
            placeholder="请大家完成后签到"
            maxlength="200"
            rows="3"
            max-rows="3"
            auto-grow
            hide-details="auto"
          />
        </div>
        <div class="checkin-field">
          <div class="checkin-field-label">截止时间（选填；提前1小时提醒，到点自动结束）</div>
          <v-text-field
            v-model="deadline"
            type="datetime-local"
            variant="outlined"
            density="compact"
            hide-details="auto"
          />
        </div>
      </v-card-text>
      <v-divider />
      <v-card-actions>
        <v-spacer />
        <v-btn color="grey" variant="flat" size="small" @click="handleCancel">取消</v-btn>
        <v-btn
          color="primary"
          variant="flat"
          size="small"
          class="ml-2"
          :disabled="!title.trim()"
          @click="handleConfirm"
        >
          发起签到
        </v-btn>
      </v-card-actions>
    </v-card>
  </v-dialog>
</template>

<script lang="ts" setup>
  import { useDialogController } from '@/composables/useDialogController'
  import { nextTick, ref, watch } from 'vue'

  const props = defineProps<{
    modelValue: boolean
  }>()

  const emit = defineEmits<{
    'update:modelValue': [value: boolean]
    confirm: [data: { title: string; description: string; deadline: number | null }]
  }>()

  const visible = ref(false)
  // 打开时重置表单 + 聚焦标题输入框
  watch(
    () => props.modelValue,
    (val) => {
      visible.value = val
      if (val) {
        title.value = ''
        description.value = ''
        deadline.value = null
        nextTick(() => {
          titleInputRef.value?.focus()
        })
      }
    }
  )
  watch(visible, (val) => {
    emit('update:modelValue', val)
  })

  const dialogCardRef = ref<HTMLElement | null>(null)
  const titleRef = ref<HTMLElement | null>(null)
  function setDialogCardRef(el: any) {
    dialogCardRef.value = el instanceof HTMLElement ? el : el?.$el || null
  }
  function setTitleRef(el: any) {
    titleRef.value = el instanceof HTMLElement ? el : el?.$el || null
  }

  const title = ref('')
  const description = ref('')
  const deadline = ref<string | null>(null)
  const titleInputRef = ref()

  const handleConfirm = () => {
    const trimmedTitle = title.value.trim()
    if (!trimmedTitle) return
    let deadlineMs: number | null = null
    if (deadline.value) {
      const t = new Date(deadline.value).getTime()
      if (!Number.isNaN(t)) deadlineMs = t
    }
    emit('confirm', {
      title: trimmedTitle,
      description: description.value.trim(),
      deadline: deadlineMs,
    })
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
  .checkin-field + .checkin-field {
    margin-top: 14px;
  }
  .checkin-field-label {
    font-size: 13px;
    color: rgba(var(--v-theme-on-surface), 0.72);
    margin-bottom: 4px;
    padding-left: 4px;
  }
  .checkin-field-required {
    color: rgba(var(--v-theme-error), 1);
  }
  :deep(.v-field__input) {
    position: relative;
  }
  :deep(input[type='datetime-local'])::-webkit-calendar-picker-indicator {
    position: absolute;
    right: 12px;
    top: 50%;
    transform: translateY(-50%);
    cursor: pointer;
    opacity: 0.55;
  }
  .checkin-field :deep(textarea) {
    scrollbar-width: thin;
    scrollbar-color: #ccc transparent;
  }
  .checkin-field :deep(textarea)::-webkit-scrollbar {
    width: 6px;
    height: 6px;
  }
  .checkin-field :deep(textarea)::-webkit-scrollbar-track {
    background: transparent;
  }
  .checkin-field :deep(textarea)::-webkit-scrollbar-thumb {
    background-color: #ccc;
    border-radius: 2px;
  }
  .checkin-field :deep(textarea)::-webkit-scrollbar-thumb:hover {
    background-color: #999;
  }
  .v-theme--dark .checkin-field :deep(textarea) {
    scrollbar-color: rgba(255, 255, 255, 0.25) transparent;
  }
  .v-theme--dark .checkin-field :deep(textarea)::-webkit-scrollbar-thumb {
    background-color: rgba(255, 255, 255, 0.25);
  }
  .v-theme--dark .checkin-field :deep(textarea)::-webkit-scrollbar-thumb:hover {
    background-color: rgba(255, 255, 255, 0.4);
  }
</style>
