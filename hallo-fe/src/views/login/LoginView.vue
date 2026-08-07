<template>
  <div class="login-page">
    <!-- 动态背景粒子 -->
    <div class="bg-particles">
      <span v-for="i in 50" :key="i" class="particle" :style="particleStyle(i)" />
    </div>

    <!-- 登录卡片 -->
    <transition name="card-enter" appear>
      <v-card class="login-card" elevation="8">
        <!-- 品牌区 -->
        <div class="brand-area">
          <div class="icon-wrap">
            <v-icon class="brand-icon" color="primary" size="44">mdi-chat-outline</v-icon>
          </div>
          <h1 class="brand-title">Hallo</h1>
          <p class="brand-subtitle">欢迎回来，请登录您的账户</p>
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

        <!-- 登录表单 -->
        <v-form ref="formRef" @submit.prevent="handleLogin">
          <v-text-field
            v-model="username"
            placeholder="请输入账号"
            prepend-inner-icon="mdi-account-outline"
            variant="outlined"
            density="comfortable"
            :rules="usernameRules"
            :disabled="submitting"
            validate-on="submit"
          />

          <v-text-field
            v-model="password"
            placeholder="请输入密码"
            :type="showPassword ? 'text' : 'password'"
            prepend-inner-icon="mdi-lock-outline"
            variant="outlined"
            density="comfortable"
            :rules="passwordRules"
            :disabled="submitting"
            validate-on="submit"
          >
            <template #append-inner>
              <v-icon
                class="toggle-password"
                :icon="showPassword ? 'mdi-eye-outline' : 'mdi-eye-off-outline'"
                @mousedown.prevent="showPassword = !showPassword"
              />
            </template>
          </v-text-field>

          <v-btn
            type="submit"
            color="primary"
            size="large"
            block
            :loading="submitting"
            :disabled="submitting"
            class="login-btn"
          >
            登录
          </v-btn>
        </v-form>

        <!-- 切换注册 -->
        <div v-if="showRegisterLink" class="switch-link">
          <span class="switch-text">还没有账户？</span>
          <router-link to="/register" class="switch-action">去注册</router-link>
        </div>
      </v-card>
    </transition>
  </div>
</template>

<script lang="ts" setup name="LoginView">
  import loginService from '@/services/loginService'
  import registerService from '@/services/registerService'
  import { useLoginUserStore } from '@/stores/loginUserStore'
  import { onMounted, ref } from 'vue'
  import { useRouter } from 'vue-router'
  import type { VForm } from 'vuetify/components'

  const loginUserStore = useLoginUserStore()
  const router = useRouter()
  const username = ref<string>('')
  const password = ref<string>('')
  const errorMessage = ref<string>('')
  const submitting = ref<boolean>(false)
  const showRegisterLink = ref<boolean>(false)

  onMounted(async () => {
    try {
      showRegisterLink.value = await registerService.getRegisterAllow()
    } catch {
      showRegisterLink.value = false
    }
  })
  const showPassword = ref<boolean>(false)
  const formRef = ref<VForm>()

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

  const usernameRules = [(v: string) => !!v || '用户名必须输入']

  const passwordRules = [(v: string) => !!v || '密码必须输入']

  // 登录按钮点击事件处理函数
  const handleLogin = async () => {
    errorMessage.value = ''

    const { valid } = await formRef.value!.validate()
    if (!valid) return

    submitting.value = true
    try {
      const response = await loginService.login(username.value, password.value)

      loginUserStore.setLoginToken(response.token)
      loginUserStore.setUser(response.user)

      router.push('/')
    } catch (error: any) {
      errorMessage.value = error.message || '登录失败，请重试'
    } finally {
      submitting.value = false
    }
  }
</script>

<style lang="less" scoped>
  @import '@styles/variables.less';

  // ========== 页面容器 ==========
  .login-page {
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
    background: @primary-color;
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
  .login-card {
    width: 100%;
    max-width: 420px;
    padding: 2.5rem 2rem 2rem;
    border-radius: 12px !important;
  }

  // ========== 品牌区 ==========
  .brand-area {
    text-align: center;
    margin-bottom: 1.75rem;
  }

  .icon-wrap {
    display: inline-flex;
    align-items: center;
    justify-content: center;
    width: 72px;
    height: 72px;
    border-radius: 20px;
    background: linear-gradient(135deg, rgba(64, 150, 255, 0.12), rgba(64, 150, 255, 0.04));
    margin-bottom: 0.75rem;
    animation: icon-float 4s ease-in-out infinite;
  }

  .brand-icon {
    animation: icon-pulse 3s ease-in-out infinite;
  }

  @keyframes icon-float {
    0%,
    100% {
      transform: translateY(0);
    }
    50% {
      transform: translateY(-4px);
    }
  }

  @keyframes icon-pulse {
    0%,
    100% {
      transform: scale(1);
    }
    50% {
      transform: scale(1.08);
    }
  }

  .brand-title {
    font-size: 1.75rem;
    font-weight: 700;
    color: @text-color;
    margin: 0 0 0.25rem;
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
    color: @primary-color;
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

  // ========== 登录按钮 ==========
  .login-btn {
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
    color: rgb(24, 103, 192);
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
