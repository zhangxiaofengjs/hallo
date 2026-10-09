<template>
  <Dialog
    v-model="visible"
    title="修改密码"
    :max-width="420"
    persistent
    :confirm-disabled="submitting"
    @confirm="submit"
  >
    <v-card-text class="pa-3">
      <v-form ref="formRef">
        <v-alert
          v-if="errorMessage"
          type="error"
          variant="tonal"
          closable
          density="compact"
          class="mb-3"
          @click:close="errorMessage = ''"
        >
          {{ errorMessage }}
        </v-alert>

        <v-text-field
          v-model="oldPassword"
          label="旧密码"
          :type="showOldPassword ? 'text' : 'password'"
          prepend-inner-icon="mdi-lock-outline"
          variant="outlined"
          density="comfortable"
          :rules="oldPasswordRules"
          :disabled="submitting"
          validate-on="submit"
          class="mb-3"
        >
          <template #append-inner>
            <v-icon
              class="toggle-password"
              :icon="showOldPassword ? 'mdi-eye-outline' : 'mdi-eye-off-outline'"
              @mousedown.prevent="showOldPassword = !showOldPassword"
            />
          </template>
        </v-text-field>

        <v-text-field
          v-model="newPassword"
          label="新密码"
          :type="showNewPassword ? 'text' : 'password'"
          prepend-inner-icon="mdi-lock-reset"
          variant="outlined"
          density="comfortable"
          :rules="newPasswordRules"
          :disabled="submitting"
          validate-on="submit"
          class="mb-3"
        >
          <template #append-inner>
            <v-icon
              class="toggle-password"
              :icon="showNewPassword ? 'mdi-eye-outline' : 'mdi-eye-off-outline'"
              @mousedown.prevent="showNewPassword = !showNewPassword"
            />
          </template>
        </v-text-field>

        <v-text-field
          v-model="confirmPassword"
          label="确认新密码"
          :type="showConfirmPassword ? 'text' : 'password'"
          prepend-inner-icon="mdi-lock-check-outline"
          variant="outlined"
          density="comfortable"
          :rules="confirmPasswordRules"
          :disabled="submitting"
          validate-on="submit"
          class="mb-1"
          @keydown.enter="submit"
        >
          <template #append-inner>
            <v-icon
              class="toggle-password"
              :icon="showConfirmPassword ? 'mdi-eye-outline' : 'mdi-eye-off-outline'"
              @mousedown.prevent="showConfirmPassword = !showConfirmPassword"
            />
          </template>
        </v-text-field>
      </v-form>
    </v-card-text>

    <template #actions>
      <v-divider />
      <v-card-actions class="pa-3">
        <v-spacer />
        <v-btn
          variant="flat"
          color="grey"
          size="small"
          :disabled="submitting"
          @click="visible = false"
        >
          取消
        </v-btn>
        <v-btn variant="flat" color="primary" size="small" :loading="submitting" @click="submit">
          确定
        </v-btn>
      </v-card-actions>
    </template>
  </Dialog>
</template>

<script setup lang="ts">
  import Dialog from '@/components/Dialog.vue'
  import { useToast } from '@/composables/useToast'
  import userService from '@/services/userService'
  import { useLoginUserStore } from '@/stores/loginUserStore'
  import { computed, ref, watch } from 'vue'
  import { useRouter } from 'vue-router'
  import type { VForm } from 'vuetify/components'

  interface Props {
    modelValue: boolean
  }

  const props = defineProps<Props>()
  const emit = defineEmits<{
    'update:modelValue': [value: boolean]
  }>()

  const visible = computed({
    get: () => props.modelValue,
    set: (val: boolean) => emit('update:modelValue', val),
  })

  const toast = useToast()
  const loginUserStore = useLoginUserStore()
  const router = useRouter()

  const oldPassword = ref('')
  const newPassword = ref('')
  const confirmPassword = ref('')
  const submitting = ref(false)
  const errorMessage = ref('')

  const showOldPassword = ref(false)
  const showNewPassword = ref(false)
  const showConfirmPassword = ref(false)

  const formRef = ref<VForm>()

  const oldPasswordRules = [(v: string) => !!v || '请输入旧密码']
  const newPasswordRules = [
    (v: string) => !!v || '请输入新密码',
    (v: string) => !v || v !== oldPassword.value || '新密码不能与原密码相同',
  ]
  const confirmPasswordRules = [
    (v: string) => !!v || '请再次输入新密码',
    (v: string) => !v || v === newPassword.value || '两次输入的新密码不一致',
  ]

  // 关闭时清空输入
  watch(visible, (val) => {
    if (!val) {
      oldPassword.value = ''
      newPassword.value = ''
      confirmPassword.value = ''
      errorMessage.value = ''
      showOldPassword.value = false
      showNewPassword.value = false
      showConfirmPassword.value = false
      formRef.value?.resetValidation()
    }
  })

  const submit = async () => {
    errorMessage.value = ''
    const { valid } = await formRef.value!.validate()
    if (!valid) return

    submitting.value = true
    try {
      await userService.changePassword(oldPassword.value, newPassword.value)
      // 修改成功：登出，携带账号跳转到登录页，方便用户用新密码重新登录
      const account = loginUserStore.user?.account ?? ''
      if (account) sessionStorage.setItem('login-prefill-account', account)
      toast.success('密码修改成功，请重新登录')
      visible.value = false
      loginUserStore.logout()
      router.replace('/login')
    } catch (error: any) {
      errorMessage.value = error?.message || '密码修改失败'
    } finally {
      submitting.value = false
    }
  }
</script>

<style scoped lang="less">
  @import '@styles/common.less';

  // ---- 密码可见切换 ----
  .toggle-password {
    cursor: pointer;
    opacity: 0.45;
    transition:
      opacity 0.2s,
      transform 0.2s;

    &:hover {
      opacity: 0.8;
      transform: scale(1.1);
    }
  }
</style>
