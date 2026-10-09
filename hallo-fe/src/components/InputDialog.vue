<!--
  InputDialog — 通用单输入框对话框：标题 + 输入框 + 确定按钮。

  Props:
    modelValue   对话框可见性（v-model）
    title        标题文字
    label        输入框上方标签，可空
    placeholder  输入框占位
    confirmText  确定按钮文字，默认 "确定"
    required     是否必填，默认 true（空值红字提示，不 emit）
    validate     额外校验（调用方传入）：true 通过，字符串为错误文案
    loading      确定按钮加载态（调用方异步提交时传入）

  Events:
    update:modelValue 可见性
    confirm           点击确定且校验通过，载荷为 trim 后的输入值
-->
<template>
  <v-dialog v-model="visible" max-width="420" persistent>
    <v-card :ref="setDialogCardRef">
      <v-card-title
        :ref="setTitleRef"
        class="text-subtitle-1"
        style="cursor: move; user-select: none"
      >
        {{ title }}
      </v-card-title>
      <v-divider />

      <v-card-text class="pt-4">
        <label v-if="label">{{ label }}</label>
        <v-text-field
          v-model="input"
          :placeholder="placeholder"
          variant="outlined"
          density="compact"
          :error-messages="errorMsg"
          @keyup.enter="submit"
          @update:model-value="errorMsg = ''"
        />
      </v-card-text>

      <v-card-actions>
        <v-spacer />
        <v-btn color="grey" variant="flat" size="small" :disabled="loading" @click="visible = false">
          取消
        </v-btn>
        <v-btn
          color="primary"
          variant="flat"
          size="small"
          :loading="loading"
          :disabled="loading"
          @click="submit"
        >
          {{ confirmText }}
        </v-btn>
      </v-card-actions>
    </v-card>
  </v-dialog>
</template>

<script setup lang="ts">
  import { computed, ref, watch } from 'vue'
  import { useDialogController } from '@/composables/useDialogController'

  interface Props {
    modelValue: boolean
    title: string
    label?: string
    placeholder?: string
    confirmText?: string
    required?: boolean
    validate?: (value: string) => true | string
    loading?: boolean
  }

  const props = withDefaults(defineProps<Props>(), {
    label: '',
    placeholder: '',
    confirmText: '确定',
    required: true,
    validate: undefined,
    loading: false,
  })

  const emit = defineEmits<{
    'update:modelValue': [value: boolean]
    confirm: [value: string]
  }>()

  const visible = computed({
    get: () => props.modelValue,
    set: (val: boolean) => emit('update:modelValue', val),
  })

  // 可拖拽对话框
  const dialogCardRef = ref<HTMLElement | null>(null)
  const titleRef = ref<HTMLElement | null>(null)
  function setDialogCardRef(el: any) { dialogCardRef.value = el instanceof HTMLElement ? el : el?.$el || null }
  function setTitleRef(el: any) { titleRef.value = el instanceof HTMLElement ? el : el?.$el || null }

  const input = ref('')
  const errorMsg = ref('')

  watch(visible, (val) => {
    if (val) {
      input.value = ''
      errorMsg.value = ''
    }
  })

  const submit = () => {
    const value = input.value?.trim() ?? ''
    if (props.required && !value) {
      errorMsg.value = '此项为必填'
      return
    }
    if (props.validate) {
      const check = props.validate(value)
      if (check !== true) {
        errorMsg.value = check
        return
      }
    }
    errorMsg.value = ''
    emit('confirm', value)
  }

  useDialogController({
    dialogRef: dialogCardRef,
    dragHandleRef: titleRef,
    onClose: () => { visible.value = false },
    onConfirm: submit,
  })
</script>


