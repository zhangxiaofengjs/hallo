<!--
  EditableFileSizeField — 文件大小行内编辑（包装 EditableTextField）

  值统一按「字节数」处理：入参可以是字节数、纯字节数字符串（如 "104857600"）或带单位
  文本（如 "100MB"），展示时格式化为 B/KB/MB/GB/TB；保存时解析回字节数（无单位按字节
  计），非法时红字提示且不退出编辑态。单位换算与校验都收在这里，调用方无需重复。

  Props:
    modelValue  字节数 / 纯字节数字符串 / 带单位文本（null、空串显示为空）
    placeholder 占位，默认 "如 500M / 30G / 2T"
    required    必填：空值时提示“请输入该项内容”，默认 false
    disabled    置灰：不显示编辑按钮（纯展示）
    onSave      保存回调，入参为解析后的字节数（清空为 null）；未改动时不回调
  Events:
    saved             保存成功，载荷为字节数
    edit-start        进入编辑态
    edit-cancel       取消编辑

  用法:
    <EditableFileSizeField :model-value="quotaBytes" required :on-save="saveQuota" />
-->
<template>
  <EditableTextField
    :model-value="displayValue"
    :placeholder="placeholder"
    :required="required"
    :disabled="disabled"
    :trim-empty-as-noop="false"
    :validate="validateText"
    :on-save="handleSave"
    @saved="handleSaved"
    @edit-start="emit('edit-start')"
    @edit-cancel="emit('edit-cancel')"
  />
</template>

<script setup lang="ts">
  import EditableTextField from '@/components/EditableTextField.vue'
  import { formatFileSize, parseFileSize } from '@/utils/fileUtil'
  import { computed } from 'vue'

  interface Props {
    /** 字节数 / 纯字节数字符串 / 带单位文本；null、空串显示为空 */
    modelValue?: string | number | null
    placeholder?: string
    required?: boolean
    disabled?: boolean
    /** 保存回调，入参为解析后的字节数（清空为 null） */
    onSave?: (bytes: number | null) => Promise<boolean | void>
  }

  const props = withDefaults(defineProps<Props>(), {
    modelValue: null,
    placeholder: '如 500M / 30G / 2T',
    required: false,
    disabled: false,
    onSave: undefined,
  })

  const emit = defineEmits<{
    saved: [bytes: number | null]
    'edit-start': []
    'edit-cancel': []
  }>()

  /** 带单位文本按单位换算；纯数字（无单位）按字节；非法或非正数返回 null */
  const toBytes = (value: string | number | null | undefined): number | null => {
    if (value == null) return null
    if (typeof value === 'number') return Number.isFinite(value) && value > 0 ? value : null
    const text = value.trim()
    if (!text) return null
    if (/^\d+$/.test(text)) {
      const bytes = Number(text)
      return bytes > 0 ? bytes : null
    }
    return parseFileSize(text)
  }

  const currentBytes = computed(() => toBytes(props.modelValue))
  const displayValue = computed(() =>
    currentBytes.value == null ? '' : formatFileSize(currentBytes.value)
  )

  const validateText = (text: string): true | string => {
    if (!text.trim()) return true
    return toBytes(text) != null ? true : '格式如 30G / 500M / 2T，或直接填字节数'
  }

  const handleSave = async (text: string): Promise<boolean | void> => {
    const bytes = toBytes(text)
    // 未改动直接退出，不发请求
    if (bytes === currentBytes.value) return
    if (!props.onSave) return
    return props.onSave(bytes)
  }

  const handleSaved = (text: string) => emit('saved', toBytes(text))
</script>
