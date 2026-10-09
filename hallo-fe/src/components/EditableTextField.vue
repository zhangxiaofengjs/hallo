<!--
  EditableTextField — 行内编辑文本框

  只读展示文本，点铅笔进入编辑态，点对勾保存（调调用方传入的 onSave），ESC 取消。
  空值或未改动时直接退出编辑态，不调 onSave。

  Props:
    modelValue  已提交的值（单向传入，不要绑草稿；提交成功后调用方经 saved 更新它）
    placeholder 输入框占位，默认 ""
    disabled    置灰：不显示编辑按钮（纯展示）
    trimEmptyAsNoop 空或未改动时视为无操作直接退出，默认 true
    required    必填：空值时提示“请输入该项内容”，默认 false
    validate    保存前校验（调用方传入）：返回 true 通过，返回字符串为错误文案，
                校验不通过时保持编辑态并红字提示
  Events:
    saved             保存成功（onSave resolve 后），载荷为保存的值
    edit-start        进入编辑态
    edit-cancel       取消编辑

  用法:
    <EditableTextField :model-value="groupName" :on-save="saveName" />

  提交动作由调用方通过 onSave 传入，失败时必须重抛以保持编辑态：
    const saveName = async (value: string) => {
      try {
        await groupService.updateGroup(groupUid, { name: value })
        toast.success('保存成功')
      } catch (error: any) {
        toast.error(error?.message || '保存失败')
        throw error
      }
    }
  onSave 抛错时保持编辑态（调用方自行 toast），成功后组件自动退出编辑态并 emit saved。
-->
<template>
  <v-text-field
    v-model="draft"
    variant="outlined"
    density="compact"
    :hide-details="!errorMsg"
    :placeholder="placeholder"
    :readonly="!editing"
    :error-messages="editing ? errorMsg : []"
    class="flex-grow-1 editable-text-field"
    @keyup.enter="editing && save()"
    @keyup.esc="cancel"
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
  </v-text-field>
</template>

<script setup lang="ts">
  import { ref, watch } from 'vue'

  interface Props {
    modelValue: string
    placeholder?: string
    disabled?: boolean
    trimEmptyAsNoop?: boolean
    /** 必填：空值时提示“请输入该项内容”，不退出编辑态 */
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
    required: false,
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

  // 外部值变更时（非编辑态）同步草稿。
  // 注意这里刻意不用 v-model 双绑草稿：输入只留在内部，提交成功才经 saved 交出去，
  // 否则“未改动直接退出”的判断会被每次击键的回写顶掉而永远成立。
  watch(
    () => props.modelValue,
    (value) => {
      if (!editing.value) {
        draft.value = value
      }
    }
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
    const value = draft.value?.trim() ?? ''
    if (props.required && !value) {
      errorMsg.value = '请输入该项内容'
      return
    }
    if (props.trimEmptyAsNoop && (!value || value === props.modelValue)) {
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

  .editable-text-field :deep(input) {
    font-size: 14px;
  }
</style>
