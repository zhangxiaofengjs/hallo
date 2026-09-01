<template>
  <v-dialog v-model="visible" max-width="500" persistent>
    <v-card :ref="setDialogCardRef">
      <v-card-title :ref="setTitleRef" class="text-subtitle-1" style="cursor: move; user-select: none;">
        {{ isEdit ? '编辑用户' : '新增用户' }}
      </v-card-title>
      <v-divider />

      <v-card-text>
        <v-form ref="formRef" v-model="formValid">
          <label>账户</label>
          <v-text-field
            v-model="formData.account"
            placeholder="请输入账户"
            variant="outlined"
            density="compact"
            :rules="[rules.required]"
            class="mb-3"
          />
          <label>姓名</label>
          <v-text-field
            v-model="formData.nickname"
            placeholder="请输入姓名"
            variant="outlined"
            density="compact"
            :rules="[rules.required]"
            class="mb-3"
          />
          <label>邮箱</label>
          <v-text-field
            v-model="formData.mail"
            placeholder="请输入邮箱"
            variant="outlined"
            density="compact"
            :rules="[rules.email]"
            class="mb-3"
          />
          <label v-if="!isEdit">初始密码</label>
          <v-text-field
            v-if="!isEdit"
            variant="outlined"
            density="compact"
            type="text"
            class="mb-3"
            value="123"
            disabled
            readonly
          />
          <label>角色</label>
          <v-select
            v-model="formData.role"
            variant="outlined"
            density="compact"
            :items="USER_ROLE_LIST"
            item-title="label"
            item-value="value"
            class="mb-3"
          />
        </v-form>
      </v-card-text>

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
          :disabled="submitting"
          @click="handleSubmit"
        >
          确定
        </v-btn>
      </v-card-actions>
    </v-card>
  </v-dialog>
</template>

<script setup lang="ts">
  import { computed, ref, watch } from 'vue'
  import type { User, UserForm } from '@/types/user'
  import { UserRoleEnum } from '@/enums/userEnum'
  import { USER_ROLE_LIST } from '@/constants/userConstant'
  import userService from '@/services/userService'
  import type BizError from '@/utils/bizErrorUtil'
  import { useToast } from '@/composables/useToast'
  import { useDialogController } from '@/composables/useDialogController'

  //定义
  const formRef = ref()
  const formValid = ref(false)
  const submitting = ref(false)
  const isEdit = computed(() => !!props.user?.uid)
  const toast = useToast()

  interface Props {
    user?: User | null
    modelValue: boolean
  }

  const props = defineProps<Props>()
  // 子组件传递父组件
  const emit = defineEmits<{
    'update:modelValue': [value: boolean]
    success: []
  }>()

  const visible = computed({
    // 取得父组件的传递的值
    get: () => props.modelValue,
    set: (val: boolean) => emit('update:modelValue', val),
  })

  // 可拖拽对话框
  const dialogCardRef = ref<HTMLElement | null>(null)
  const titleRef = ref<HTMLElement | null>(null)
  function setDialogCardRef(el: any) { dialogCardRef.value = el instanceof HTMLElement ? el : el?.$el || null }
  function setTitleRef(el: any) { titleRef.value = el instanceof HTMLElement ? el : el?.$el || null }
  //设定表单规则
  const rules = {
    required: (v: string) => !!v || '此项为必填',
    email: (v: string) => !v || /.+@.+\..+/.test(v) || '请输入有效的邮箱地址',
  }
  // 设定默认值
  const createDefaultFormData = (): UserForm => ({
    uid: '',
    account: '',
    nickname: '',
    mail: '',
    role: UserRoleEnum.USER,
  })

  const formData = ref<UserForm>(createDefaultFormData())

  const syncFormData = (user?: User | null) => {
    //编辑时显示用户信息
    if (user) {
      formData.value = {
        uid: user.uid,
        account: user.account || '',
        nickname: user.nickname || '',
        mail: user.mail || '',
        role: user.role ?? UserRoleEnum.USER,
      }
      return
    }
    //新增时显示默认值
    formData.value = createDefaultFormData()
  }

  watch(visible, (currentVisible) => {
    if (currentVisible) {
      syncFormData(props.user)
    }
  })

  const handleSubmit = async () => {
    const { valid } = await formRef.value.validate()
    //先检验
    if (!valid) {
      return
    }
    submitting.value = true
    try {
      if (isEdit.value) {
        await userService.updateUser(formData.value)
        toast.success('编辑成功')
      } else {
        await userService.addUser(formData.value)
        toast.success('新增成功')
      }
      visible.value = false
      emit('success')
    } catch (err) {
      const error = err as BizError
      toast.error(error.message)
    } finally {
      submitting.value = false
    }
  }

  useDialogController({
    dialogRef: dialogCardRef,
    dragHandleRef: titleRef,
    onClose: () => { visible.value = false },
    onConfirm: handleSubmit,
  })
</script>

<style scoped>
  .v-card {
    font-family: 'Microsoft YaHei', '微软雅黑', sans-serif;
  }
</style>
