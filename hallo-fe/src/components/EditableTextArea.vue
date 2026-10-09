<!-- EditableTextArea — EditableTextField 的多行版本（多 rows/autoGrow），其余相同 -->
<template>
  <v-textarea
    v-model="draft"
    variant="outlined"
    density="compact"
    :hide-details="!errorMsg"
    :placeholder="placeholder"
    :rows="rows"
    :auto-grow="autoGrow"
    :readonly="!editing"
    :error-messages="editing ? errorMsg : []"
    class="editable-text-area"
  >
    <template v-if="!disabled" v-slot:append-inner>
      <v-btn
        :icon="editing ? 'mdi-check' : 'mdi-pencil'"
        color="primary"
        variant="text"
        size="x-small"
        class="edit-icon-btn"
        :title="editing ? '保存' : '编辑'"
        :loading="saving"
        @click="editing ? save() : start()"
      />
    </template>
  </v-textarea>
</template>

<script setup lang="ts">
  import { ref, watch } from 'vue'

  interface Props {
    modelValue: string
    placeholder?: string
    disabled?: boolean
    trimEmptyAsNoop?: boolean
    rows?: number
    autoGrow?: boolean
    /** 必填：空值时提示“请输入该项内容”，默认 false */
    required?: boolean
    /**
     * 保存动作由调用方传入。
     * 返回 false 表示失败（保持编辑态）；void/true 走成功分支。
     * 抛错同样保持编辑态（兼容旧写法，但推荐返回 false 更明确）。
     */
    onSave?: (value: string) => Promise<boolean | void>
    /** 保存前校验由调用方传入：true 通过，字符串为错误文案 */
    validate?: (value: string) => true | string
  }

  const props = withDefaults(defineProps<Props>(), {
    placeholder: '',
    disabled: false,
    trimEmptyAsNoop: true,
    rows: 2,
    autoGrow: true,
    onSave: undefined,
    validate: undefined,
  })

  const emit = defineEmits<{
    saved: [value: string]
    'edit-start': []
    'edit-cancel': []
  }>()

  const draft = ref(props.modelValue)
  const editing = ref(false)
  const saving = ref(false)
  const errorMsg = ref('')

  // 外部值变更时（非编辑态）同步草稿；输入只留在内部，经 saved 交出去
  watch(
    () => props.modelValue,
    (value) => {
      if (!editing.value) {
        draft.value = value
      }
    },
  )

  const start = () => {
    draft.value = props.modelValue
    editing.value = true
    saving.value = false
    errorMsg.value = ''
    emit('edit-start')
  }

  const cancel = () => {
    draft.value = props.modelValue
    editing.value = false
    saving.value = false
    errorMsg.value = ''
    emit('edit-cancel')
  }

  const save = async () => {
    // 多行文本不过滤首尾空行语义：只判“未改动”退出，空值本身允许提交（由调用方决定）
    const value = draft.value ?? ''
    if (props.required && !value.trim()) {
      errorMsg.value = '请输入该项内容'
      return
    }
    if (props.trimEmptyAsNoop && value === props.modelValue) {
      editing.value = false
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
    if (!props.onSave) {
      emit('saved', value)
      editing.value = false
      return
    }
    saving.value = true
    try {
      const ok = await props.onSave(value)
      if (ok === false) {
        return
      }
      emit('saved', value)
      editing.value = false
    } finally {
      saving.value = false
    }
  }

  defineExpose({ start, cancel, save, editing, saving })
</script>

<style scoped>
  .edit-icon-btn {
    min-width: 0;
    width: 24px;
    height: 24px;
    padding: 0;
    margin: -1px;
    border-radius: 4px;
  }

  .editable-text-area :deep(textarea) {
    font-size: 14px;
  }
</style>
