<template>
  <Dialog
    v-model="visible"
    :title="isEdit ? '编辑计划任务' : '新建计划任务'"
    :max-width="560"
    persistent
    @confirm="handleSubmit"
  >
    <v-card-text>
      <v-form ref="formRef" v-model="formValid">
        <label>事件内容</label>
        <v-textarea
          v-model="formData.requirement"
          placeholder="请输入事件的内容"
          variant="outlined"
          density="compact"
          rows="5"
          auto-grow
          :rules="[rules.required]"
        />

        <div class="d-flex align-start ga-3 mt-2">
          <v-switch
            v-model="formData.status"
            :true-value="ScheduledTaskStatusEnum.ACTIVE"
            :false-value="ScheduledTaskStatusEnum.UNACTIVE"
            label="提醒我"
            color="primary"
            density="compact"
            hide-details
            inset
            class="mt-0 flex-shrink-0"
          />

          <CronExpressionField
            v-model="formData.cronExpression"
            v-model:error="cronError"
            :disabled="formData.status === ScheduledTaskStatusEnum.UNACTIVE"
            class="flex-grow-1 min-w-0"
          />
        </div>
      </v-form>
    </v-card-text>

    <template #actions>
      <v-divider />
      <v-card-actions>
        <v-spacer />
        <v-btn
          color="grey"
          variant="flat"
          size="small"
          :disabled="submitting"
          @click="visible = false"
        >
          取消
        </v-btn>
        <v-btn
          color="primary"
          variant="flat"
          size="small"
          :loading="submitting"
          :disabled="submitting || !!cronError"
          @click="handleSubmit"
        >
          确定
        </v-btn>
      </v-card-actions>
    </template>
  </Dialog>
</template>

<script setup lang="ts">
  import Dialog from '@/components/Dialog.vue'
  import { useToast } from '@/composables/useToast'
  import { ScheduledTaskStatusEnum } from '@/enums/scheduledTaskEnum'
  import scheduledTaskService from '@/services/scheduledTaskService'
  import type { ScheduledTaskForm } from '@/types/scheduledTask'
  import type BizError from '@/utils/bizErrorUtil'
  import { clientTimeZone } from '@/utils/dateUtil'
  import { computed, ref, watch } from 'vue'
  import CronExpressionField from './CronExpressionField.vue'

  interface Props {
    modelValue: boolean
    // 表单内容：新建时是 id 为 null 的草稿，编辑时是选中的任务
    task: ScheduledTaskForm
  }

  const props = defineProps<Props>()
  const emit = defineEmits<{
    'update:modelValue': [value: boolean]
    success: []
  }>()

  const toast = useToast()
  const formRef = ref()
  const formValid = ref(false)
  const submitting = ref(false)
  // 表达式合法与否由 CronExpressionField 向后端问，这里只接收结果用于禁用「确定」
  const cronError = ref('')
  const isEdit = computed(() => !!props.task.id)

  const visible = computed({
    get: () => props.modelValue,
    set: (val: boolean) => emit('update:modelValue', val),
  })

  const rules = {
    required: (v: string) => !!v || '此项为必填',
  }

  const formData = ref<ScheduledTaskForm>({ ...props.task })

  // 打开时以入参为准；时刻按当前客户端时区解释，保存时一起落库
  // immediate：命令式挂载时初始 modelValue 就是 true
  watch(
    visible,
    (currentVisible) => {
      if (!currentVisible) return
      formData.value = { ...props.task, timeZone: clientTimeZone() }
      cronError.value = ''
      formRef.value?.resetValidation()
    },
    { immediate: true }
  )

  const handleSubmit = async () => {
    const { valid } = await formRef.value.validate()
    if (!valid || cronError.value) return
    submitting.value = true
    try {
      if (isEdit.value) {
        await scheduledTaskService.updateTask(formData.value)
        toast.success('修改成功')
      } else {
        await scheduledTaskService.addTask(formData.value)
        toast.success('新建成功')
      }
      visible.value = false
      emit('success')
    } catch (err) {
      toast.error((err as BizError).message)
    } finally {
      submitting.value = false
    }
  }
</script>
