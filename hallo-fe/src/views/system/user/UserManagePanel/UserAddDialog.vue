<template>
  <Dialog
    v-model="visible"
    :title="isEdit ? '编辑用户' : '新增用户'"
    :max-width="500"
    persistent
    @confirm="handleSubmit"
  >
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
        <label v-if="!isEdit">空间</label>
        <v-select
          v-if="!isEdit"
          v-model="formData.spaceUids"
          :items="spaceOptions"
          item-title="name"
          item-value="spaceUid"
          multiple
          variant="outlined"
          density="compact"
          placeholder="请选择要加入的空间（可多选）"
          class="mb-3"
        />
        <label v-if="!isEdit">初始密码</label>
        <v-text-field
          v-if="!isEdit"
          v-model="formData.password"
          variant="outlined"
          density="compact"
          type="text"
          readonly
          class="mb-3"
        >
          <template #append-inner>
            <v-icon
              class="cursor-pointer"
              icon="mdi-refresh"
              title="重新生成"
              @click="generatePassword"
            />
            <v-icon
              class="cursor-pointer"
              icon="mdi-content-copy"
              title="复制密码"
              @click="copyPassword"
            />
          </template>
        </v-text-field>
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
          :disabled="submitting"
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
  import { useComDialog } from '@/composables/useComDialog'
  import { useToast } from '@/composables/useToast'
  import { USER_ROLE_LIST } from '@/constants/userConstant'
  import { UserRoleEnum } from '@/enums/userEnum'
  import systemSpaceService from '@/services/systemSpaceService'
  import userService from '@/services/userService'
  import type { AdminSpace } from '@/types/space'
  import type { AddUserForm, User } from '@/types/user'
  import type BizError from '@/utils/bizErrorUtil'
  import { computed, ref, watch } from 'vue'

  //定义
  const formRef = ref()
  const formValid = ref(false)
  const submitting = ref(false)
  const isEdit = computed(() => !!props.user?.uid)
  const toast = useToast()
  const dialog = useComDialog()
  const spaceOptions = ref<AdminSpace[]>([])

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

  //设定表单规则
  const rules = {
    required: (v: string) => !!v || '此项为必填',
    email: (v: string) => !v || /.+@.+\..+/.test(v) || '请输入有效的邮箱地址',
  }
  // 设定默认值
  const createDefaultFormData = (): AddUserForm => ({
    uid: '',
    account: '',
    nickname: '',
    mail: '',
    role: UserRoleEnum.USER,
    spaceUids: [],
    password: '',
  })

  const formData = ref<AddUserForm>(createDefaultFormData())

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

  const loadSpaces = async () => {
    try {
      spaceOptions.value = await systemSpaceService.getSpaceList()
    } catch {
      spaceOptions.value = []
      toast.error('空间列表加载失败')
    }
  }

  // 生成 6 位随机初始密码（小写字母 + 数字），与后端 PasswordPolicy 规则一致
  const generatePassword = () => {
    const chars = 'abcdefghijklmnopqrstuvwxyz0123456789'
    const values = new Uint32Array(6)
    crypto.getRandomValues(values)
    let pwd = ''
    for (let i = 0; i < 6; i++) {
      pwd += chars[values[i] % chars.length]
    }
    formData.value.password = pwd
  }

  const copyPassword = async () => {
    try {
      await navigator.clipboard.writeText(formData.value.password ?? '')
      toast.success('密码已复制')
    } catch {
      toast.error('复制失败')
    }
  }

  watch(visible, (currentVisible) => {
    if (currentVisible) {
      syncFormData(props.user)
      if (!isEdit.value) {
        void loadSpaces()
        generatePassword()
      }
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
      let password: string | null = null
      if (isEdit.value) {
        await userService.updateUser(formData.value)
        toast.success('编辑成功')
      } else {
        password = await userService.addUser(formData.value)
      }
      visible.value = false
      emit('success')
      if (password) {
        dialog.showOK({
          title: '新增成功，请保存初始密码',
          text: password,
        })
      }
    } catch (err) {
      const error = err as BizError
      toast.error(error.message)
    } finally {
      submitting.value = false
    }
  }
</script>
