<template>
  <v-theme-provider theme="light">
    <div class="register-page">
      <!-- 动态背景粒子 -->
      <div class="bg-particles">
        <span v-for="i in 50" :key="i" class="particle" :style="particleStyle(i)" />
      </div>

      <!-- 注册卡片 -->
      <transition name="card-enter" appear>
        <v-card class="register-card" elevation="8">
          <!-- 品牌区 -->
          <div class="brand-area">
            <div class="brand-row">
              <img src="/logo.png" class="brand-icon" alt="Hallo" />
              <h1 class="brand-title">Hallo</h1>
            </div>
            <p class="brand-subtitle">创建新账户，开始聊天</p>
          </div>

          <!-- 错误提示区 -->
          <transition name="alert-slide">
            <v-alert
              v-if="errorMessage"
              type="error"
              variant="tonal"
              closable
              class="error-alert"
              @click:close="errorMessage = ''"
            >
              <template #prepend>
                <v-icon>mdi-alert-circle-outline</v-icon>
              </template>
              {{ errorMessage }}
            </v-alert>
          </transition>

          <!-- 注册表单 -->
          <v-form ref="formRef" @submit.prevent="handleRegister">
            <v-text-field
              v-model="account"
              placeholder="请输入账号"
              prepend-inner-icon="mdi-account-outline"
              variant="outlined"
              density="comfortable"
              :rules="accountRules"
              :disabled="submitting || registerClosed"
            />

            <v-text-field
              v-model="nickname"
              placeholder="请输入昵称"
              prepend-inner-icon="mdi-badge-account-outline"
              variant="outlined"
              density="comfortable"
              :rules="nicknameRules"
              :disabled="submitting || registerClosed"
            />

            <v-text-field
              v-model="password"
              placeholder="请输入密码"
              :type="showPassword ? 'text' : 'password'"
              prepend-inner-icon="mdi-lock-outline"
              variant="outlined"
              density="comfortable"
              :rules="passwordRules"
              :disabled="submitting || registerClosed"
            >
              <template #append-inner>
                <v-icon
                  class="toggle-password"
                  :icon="showPassword ? 'mdi-eye-outline' : 'mdi-eye-off-outline'"
                  @mousedown.prevent="showPassword = !showPassword"
                />
              </template>
            </v-text-field>

            <v-text-field
              v-model="confirmPassword"
              placeholder="请再次输入密码"
              :type="showConfirmPassword ? 'text' : 'password'"
              prepend-inner-icon="mdi-lock-check-outline"
              variant="outlined"
              density="comfortable"
              :rules="confirmPasswordRules"
              :disabled="submitting || registerClosed"
            >
              <template #append-inner>
                <v-icon
                  class="toggle-password"
                  :icon="showConfirmPassword ? 'mdi-eye-outline' : 'mdi-eye-off-outline'"
                  @mousedown.prevent="showConfirmPassword = !showConfirmPassword"
                />
              </template>
            </v-text-field>

            <v-text-field
              v-model="mail"
              placeholder="请输入邮箱"
              prepend-inner-icon="mdi-email-outline"
              variant="outlined"
              density="comfortable"
              :rules="mailRules"
              :disabled="submitting || registerClosed"
            />

            <v-text-field
              v-model="spaceInviteCode"
              placeholder="请输入6位空间邀请码"
              prepend-inner-icon="mdi-ticket-confirmation-outline"
              variant="outlined"
              density="comfortable"
              :rules="spaceInviteCodeRules"
              :disabled="submitting || registerClosed"
            />

            <v-btn
              type="submit"
              color="primary"
              size="large"
              block
              :loading="submitting"
              :disabled="submitting || registerClosed"
              class="register-btn"
            >
              注册
            </v-btn>
          </v-form>

          <!-- 切换登录 -->
          <div class="switch-link">
            <span class="switch-text">已有账户？</span>
            <router-link to="/login" class="switch-action">去登录</router-link>
          </div>
        </v-card>
      </transition>
    </div>
  </v-theme-provider>
</template>

<script lang="ts" setup name="RegisterView">
  import { useToast } from '@/composables/useToast'
  import registerService from '@/services/registerService'
  import { onMounted, ref } from 'vue'
  import { useRouter } from 'vue-router'
  import type { VForm } from 'vuetify/components'

  const router = useRouter()
  const toast = useToast()
  const account = ref<string>('')
  const nickname = ref<string>('')
  const password = ref<string>('')
  const confirmPassword = ref<string>('')
  const mail = ref<string>('')
  const spaceInviteCode = ref<string>('')
  const errorMessage = ref<string>('')
  const submitting = ref<boolean>(false)
  const showPassword = ref<boolean>(false)
  const showConfirmPassword = ref<boolean>(false)
  const formRef = ref<VForm>()
  // 注册权限已关闭：禁用表单，避免反复提交
  const registerClosed = ref<boolean>(false)

  // 进入页面时实时检查注册权限（绕过缓存），权限已关闭则提示后回到登录页
  onMounted(async () => {
    try {
      const allow = await registerService.getRegisterAllow(true)
      if (!allow) {
        registerClosed.value = true
        errorMessage.value = '注册权限已关闭'
        // 稍作停留让用户看清提示后回到登录页
        setTimeout(() => router.push('/login'), 1500)
      }
    } catch {
      // 请求失败不阻断，提交时再次检查并由后端兜底
    }
  })

  // 随机粒子样式
  const particleStyle = (i: number) => {
    const size = 8 + Math.sin(i * 7) * 6
    return {
      width: `${size}px`,
      height: `${size}px`,
      left: `${(i * 37 + 13) % 100}%`,
      bottom: `${10 + ((i * 23) % 80)}%`,
      animationDelay: `${(i * 0.7) % 8}s`,
      animationDuration: `${6 + (i % 5) * 2}s`,
      opacity: 0.25 + (i % 3) * 0.1,
    }
  }

  const accountRules = [
    (v: string) => !!v || '账号必须输入',
    (v: string) => /^[a-zA-Z0-9]+$/.test(v) || '账号只能由字母和数字组成',
    (v: string) => (v && v.length <= 50) || '账号最多50个字符',
  ]

  const nicknameRules = [
    (v: string) => !!v || '昵称必须输入',
    (v: string) => (v && v.length <= 50) || '昵称最多50个字符',
  ]

  const passwordRules = [
    (v: string) => !!v || '密码必须输入',
    (v: string) => (v && v.length >= 6) || '密码至少6位',
  ]

  const confirmPasswordRules = [
    (v: string) => !!v || '请再次输入密码',
    (v: string) => v === password.value || '两次输入的密码不一致',
  ]

  const mailRules = [
    (v: string) => !!v || '邮箱必须输入',
    (v: string) => /^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(v) || '请输入有效的邮箱地址',
  ]

  // 邀请码必填：注册成功后自动加入对应空间
  const spaceInviteCodeRules = [
    (v: string) => !!v || '空间邀请码必须输入',
    (v: string) => !v || /^[A-Za-z0-9]{6}$/.test(v) || '空间邀请码必须为6位字母或数字',
  ]

  // 注册按钮点击事件处理函数
  const handleRegister = async () => {
    errorMessage.value = ''

    // 先实时检查注册权限，权限已关闭则无需再校验表单
    try {
      const allow = await registerService.getRegisterAllow(true)
      if (!allow) {
        registerClosed.value = true
        errorMessage.value = '注册权限已关闭'
        // 稍作停留让用户看清提示后回到登录页
        setTimeout(() => router.push('/login'), 1500)
        return
      }
    } catch {
      // 请求失败继续往下走，由后端兜底校验
    }

    const { valid } = await formRef.value!.validate()
    if (!valid) return

    submitting.value = true
    try {
      await registerService.register(
        account.value,
        password.value,
        nickname.value,
        mail.value,
        spaceInviteCode.value.trim()
      )

      // 邀请码注册后会自动加入对应空间，直接回到登录页
      toast.success('注册成功，请登录')
      await router.push('/login')
    } catch (error: any) {
      errorMessage.value = error.message || '注册失败，请重试'
    } finally {
      submitting.value = false
    }
  }
</script>

<style lang="less" scoped>
  @import '@styles/variables.less';

  // ========== 页面容器 ==========
  .register-page {
    position: relative;
    display: flex;
    align-items: center;
    justify-content: center;
    min-height: 100vh;
    background-color: #e0eaf7;
    padding: @padding-lg;
    overflow: hidden;
  }

  // ========== 动态粒子背景 ==========
  .bg-particles {
    position: absolute;
    inset: 0;
    pointer-events: none;
  }

  .particle {
    position: absolute;
    border-radius: 50%;
    background: rgb(var(--v-theme-primary));
    animation-name: float-up;
    animation-timing-function: linear;
    animation-iteration-count: infinite;
  }

  @keyframes float-up {
    0% {
      transform: translateY(0) scale(1);
      opacity: 0;
    }
    10% {
      opacity: 0.3;
    }
    90% {
      opacity: 0.2;
    }
    100% {
      transform: translateY(-110vh) scale(0.3);
      opacity: 0;
    }
  }

  // ========== 卡片入场动画 ==========
  .card-enter-enter-active {
    transition: all 0.6s cubic-bezier(0.22, 1, 0.36, 1);
  }

  .card-enter-enter-from {
    opacity: 0;
    transform: translateY(30px) scale(0.96);
  }

  // ========== 卡片 ==========
  .register-card {
    width: 100%;
    max-width: 420px;
    padding: 2rem 2rem 1.5rem;
    border-radius: 12px !important;
  }

  // ========== 品牌区 ==========
  .brand-area {
    text-align: center;
    margin-bottom: 1.75rem;
  }

  .brand-row {
    display: inline-flex;
    align-items: center;
    justify-content: center;
    gap: 8px;
    margin-bottom: 0.75rem;
  }

  .brand-icon {
    width: 36px;
    height: 36px;
    object-fit: contain;
  }

  .brand-title {
    font-size: 1.75rem;
    font-weight: 700;
    color: rgb(var(--v-theme-primary));
    margin: 0;
    letter-spacing: 0.5px;
  }

  .brand-subtitle {
    font-size: 0.9rem;
    color: @secondary-text-color;
    margin: 0;
  }

  // ========== 错误提示滑入 ==========
  .alert-slide-enter-active {
    transition: all 0.35s cubic-bezier(0.22, 1, 0.36, 1);
  }

  .alert-slide-leave-active {
    transition: all 0.2s ease-in;
  }

  .alert-slide-enter-from {
    opacity: 0;
    transform: translateY(-12px);
    max-height: 0;
  }

  .alert-slide-enter-to {
    opacity: 1;
    transform: translateY(0);
    max-height: 80px;
  }

  .alert-slide-leave-to {
    opacity: 0;
    transform: translateY(-8px);
  }

  .error-alert {
    margin-bottom: 1rem;
  }

  // ========== 错误提示贴紧当前输入框底部 ==========
  :deep(.v-input__details) {
    align-items: flex-start;
    padding-top: 2px;
  }

  // ========== 输入框聚焦蓝色 ==========
  :deep(.v-field--focused .v-field__outline) {
    --v-field-border-opacity: 1;
    color: rgb(var(--v-theme-primary));
  }

  // ========== 密码可见切换 ==========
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

  // ========== 注册按钮 ==========
  .register-btn {
    margin-top: 0.75rem;
  }

  // ========== 切换链接 ==========
  .switch-link {
    text-align: center;
    margin-top: 1.25rem;
    padding-top: 1rem;
    border-top: 1px solid rgba(0, 0, 0, 0.06);
  }

  .switch-text {
    color: @secondary-text-color;
    font-size: 0.9rem;
  }

  .switch-action {
    color: rgb(var(--v-theme-primary));
    font-size: 0.9rem;
    font-weight: 500;
    text-decoration: none;
    margin-left: 0.25rem;
    transition: opacity 0.2s;

    &:hover {
      opacity: 0.8;
      text-decoration: underline;
    }
  }
</style>
