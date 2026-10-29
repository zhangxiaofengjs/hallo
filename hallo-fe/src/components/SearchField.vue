<!--
  SearchField — 带内置防抖的查找输入框。

  输入即时回显，停止输入 debounce 毫秒后才把防抖值经 v-model 交给父级；
  具体过滤逻辑由调用方按该值处理。父级从外部改 modelValue（如清空）会立即
  同步输入框并取消挂起的防抖，避免旧值回弹。

  Props:
    modelValue   防抖后的关键词（v-model）
    label        标签文字，默认空
    placeholder  占位文字，默认空
    debounce     防抖延时（毫秒），默认 300

  Events:
    update:modelValue  防抖后的关键词

  用法:
    <SearchField v-model="keyword" label="查找成员" placeholder="输入姓名或账户" />

  注意：根元素即 v-text-field，调用方传入的 class / 其他属性会透传到输入框上。
-->
<template>
  <v-text-field
    ref="textFieldRef"
    :model-value="text"
    :label="label"
    :placeholder="placeholder"
    prepend-inner-icon="mdi-magnify"
    variant="outlined"
    density="compact"
    hide-details
    clearable
    single-line
    @update:model-value="onInput"
    @focus="handleFocus"
  />
</template>

<script setup lang="ts">
  import { nextTick, onUnmounted, ref, watch } from 'vue'

  interface Props {
    modelValue?: string
    label?: string
    placeholder?: string
    debounce?: number
  }

  const props = withDefaults(defineProps<Props>(), {
    modelValue: '',
    label: '',
    placeholder: '',
    debounce: 300,
  })

  const emit = defineEmits<{
    'update:modelValue': [value: string]
  }>()

  const text = ref(props.modelValue)
  const textFieldRef = ref()
  let timer: ReturnType<typeof setTimeout> | null = null

  const clearTimer = () => {
    if (timer) {
      clearTimeout(timer)
      timer = null
    }
  }

  // 外部值变更（如父级清空）：立即同步并取消挂起的防抖，防止旧值回弹
  watch(
    () => props.modelValue,
    (value) => {
      const next = value ?? ''
      if (next === text.value) return
      clearTimer()
      text.value = next
    }
  )

  const onInput = (value: string | null) => {
    text.value = value ?? ''
    clearTimer()
    timer = setTimeout(() => emit('update:modelValue', text.value), props.debounce)
  }

  const handleFocus = () => {
    nextTick(() => {
      const input = textFieldRef.value?.$el?.querySelector?.('input')
      input?.select()
    })
  }

  onUnmounted(clearTimer)
</script>

<style scoped>
  /* compact outlined 默认 40px；压到 36px，上下各留 6px 让文字居中 */
  :deep(.v-field) {
    --v-input-control-height: 36px;
  }

  :deep(.v-field__input) {
    min-height: 36px;
    padding-top: 6px;
    padding-bottom: 6px;
    font-size: 14px;
  }
</style>
