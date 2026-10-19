<template>
  <div>
    <v-text-field
      v-model="expression"
      :placeholder="placeholder"
      variant="outlined"
      density="compact"
      spellcheck="false"
      append-inner-icon="mdi-pencil"
      :rules="[rules.required]"
      :disabled="disabled"
      hide-details="auto"
      class="mb-1"
      @click:append-inner="openEditor"
    />
    <!-- 校验失败的红字 / 表达式含义：不走输入框的 error-messages，输入框始终是普通可编辑状态 -->
    <div class="cron-desc mb-3" :class="{ 'cron-desc--error': !!error }">
      {{ error || description }}
    </div>

    <CronEditorDialog
      v-model="editorVisible"
      :expression="expression"
      @confirm="handleEditorConfirm"
    />
  </div>
</template>

<script setup lang="ts">
  import scheduledTaskService from '@/services/scheduledTaskService'
  import type BizError from '@/utils/bizErrorUtil'
  import { describeCron, parseCron } from '@/utils/cronUtil'
  import { clientTimeZone } from '@/utils/dateUtil'
  import { computed, onUnmounted, ref, watch } from 'vue'
  import CronEditorDialog from './CronEditorDialog.vue'

  interface Props {
    modelValue: string
    // 后端校验不通过时的提示（与调度器同一套引擎，只有服务端说了算）
    error?: string
    placeholder?: string
    // 停用任务时整个编辑器不可用
    disabled?: boolean
  }

  const props = withDefaults(defineProps<Props>(), {
    error: '',
    placeholder: '如 0 0 9 * * ?',
    disabled: false,
  })
  const emit = defineEmits<{
    'update:modelValue': [value: string]
    'update:error': [value: string]
  }>()

  const expression = computed({
    get: () => props.modelValue,
    set: (value: string) => emit('update:modelValue', value),
  })

  const error = computed({
    get: () => props.error,
    set: (value: string) => emit('update:error', value),
  })

  const editorVisible = ref(false)

  const rules = {
    required: (v: string) => !!v || '此项为必填',
  }

  // 中文含义：只描述编辑器能完整表示的规则，认不出来时留空；时刻按当前客户端时区解释
  const description = computed(() => {
    const text = props.modelValue.trim()
    if (!text) return ''
    const parsed = parseCron(text)
    return parsed ? describeCron(parsed, clientTimeZone()) : ''
  })

  const handleEditorConfirm = (cron: string) => {
    expression.value = cron
  }

  // 停用时不进编辑器（字段本身也是 disabled）
  const openEditor = () => {
    if (props.disabled) return
    editorVisible.value = true
  }

  // 表达式是否合法只有后端说得准（与调度器同一套 Quartz 引擎），这里防抖后校验
  const VALIDATE_DEBOUNCE = 400
  let validateTimer: ReturnType<typeof setTimeout> | null = null

  const validate = async (cron: string) => {
    const text = cron.trim()
    if (!text) {
      error.value = ''
      return
    }
    try {
      await scheduledTaskService.previewCron(text)
      // 结果回来时表达式已经改过，丢弃这次结果
      if (text !== props.modelValue.trim()) return
      error.value = ''
    } catch (err) {
      if (text !== props.modelValue.trim()) return
      error.value = (err as BizError).message
    }
  }

  watch(
    () => props.modelValue,
    (cron) => {
      if (validateTimer) clearTimeout(validateTimer)
      validateTimer = setTimeout(() => void validate(cron), VALIDATE_DEBOUNCE)
    },
    // 打开表单时可能已带预填表达式：挂载就先校验一次
    { immediate: true }
  )

  onUnmounted(() => {
    if (validateTimer) clearTimeout(validateTimer)
  })
</script>

<style scoped>
  .cron-desc {
    color: rgba(var(--v-theme-on-surface), 0.6);
    font-size: 13px;
  }

  .cron-desc--error {
    color: rgb(var(--v-theme-error));
  }
</style>
