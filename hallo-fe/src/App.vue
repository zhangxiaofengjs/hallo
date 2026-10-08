<template>
  <v-app>
    <RouterView />
  </v-app>
  

  <!-- 全局错误对话框 -->
  <!-- <ErrorDialogComponent
    v-model:visible="errorDialogState.visible"
    :message="errorDialogState.message"
    :details="errorDialogState.details"
    :auto-close="errorDialogState.autoClose"
    :auto-close-delay="errorDialogState.autoCloseDelay"
  /> -->
</template>

<script setup lang="ts">
  import { RouterView, useRouter } from 'vue-router'
  import { onMounted, onUnmounted, watch } from 'vue'
  import { useLogin } from '@/composables/useLogin'
  import { useLoginUserStore } from '@/stores/loginUserStore'
  import { useWebSocketStore } from '@/stores/websocketStore'
  import { ConnectionStatus } from '@/enums/websocketEnum'
  import { UserStatusEnum } from '@/enums/userEnum'
  import { useThemeStore } from '@/stores/themeStore'
  import { useSecondaryPanelStore } from '@/stores/secondaryPanelStore'
  import { useUnreadSpaceStore } from '@/stores/unreadSpaceStore'
  import logService from './utils/logUtil'

  // 恢复并应用用户保存的主题色（登录前后都生效；主题状态收敛在 themeStore 单源）
  useThemeStore().initTheme()

  const loginUserStore = useLoginUserStore()
  const { loginWithToken } = useLogin()
  const websocketStore = useWebSocketStore()
  const secondaryPanelStore = useSecondaryPanelStore()
  const router = useRouter()

  // 获取全局错误对话框状态

  // 同步登录用户在线状态：WebSocket 连接成功即视为在线，断开即离线。
  // 同时监听 connectionStatus 与 user 两个来源，规避竞态：登录接口返回的 DB 状态是「离线」，
  // 若它晚于 WebSocket 连接成功才写入 user（自动登录/手动登录均可能），非 immediate 的
  // connectionStatus 监听不会再触发，状态点便无法翻回绿色。这里只要 user 变化且 WS 已连接，
  // 就立即纠正回「在线」。
  const syncUserOnlineStatus = () => {
    const current = loginUserStore.user
    if (!current) return
    const target =
      websocketStore.connectionStatus === ConnectionStatus.CONNECTED
        ? UserStatusEnum.ONLINE
        : UserStatusEnum.OFFLINE
    if (current.status === target) return
    loginUserStore.setUser({ ...current, status: target })
  }
  watch(() => websocketStore.connectionStatus, syncUserOnlineStatus)
  watch(() => loginUserStore.user, syncUserOnlineStatus)

  // 监听用户登录状态变化
  watch(
    () => loginUserStore.user,
    (newUser, oldUser) => {
      if (newUser && newUser.uid !== oldUser?.uid) {
        // 用户登录，初始化 WebSocket 连接
        // 按 uid 判断而非对象引用：在线状态翻转（同一用户新对象）不触发重连，避免 WebSocket 双连接
        logService.log('用户登录，初始化 WebSocket 连接')
        // 零空间用户不建连：握手同样要求 X-Space-Uid，建了也会被拒。
        // 等其被分配空间、切过去时由 SpaceSwitcher 统一建连
        if ((newUser.spaces?.length ?? 0) > 0) {
          websocketStore.connect(newUser)
        } else {
          logService.log('用户无空间，暂不建立 WebSocket 连接')
        }
        // 消息列 Tab 由登录流程显式加载：手动登录（LoginView）仅加载不展开；
        // 自动登录成功（onMounted）按本标签页会话状态恢复
      } else if (!newUser && oldUser) {
        // 用户登出，断开 WebSocket 连接
        logService.log('用户登出，断开 WebSocket 连接')
        secondaryPanelStore.clear()
        // 未读数属于登录态，登出即清空，避免下个登录用户看到上一个人的角标
        useUnreadSpaceStore().clear()
        websocketStore.disconnect()
        // 跳转到登录页面
        logService.log('跳转到登录页面')
        router.push('/login')
      } else if (!newUser) {
        // 没有用户登录，跳转到登录页面
        logService.log('没有用户登录，跳转到登录页面')
        router.push('/login')
      }
    },
    { immediate: true }
  )

  // 应用启动时检查是否有已登录用户
  onMounted(async () => {
    logService.log('应用启动，检查登录状态')

    const userToken = loginUserStore.loginToken
    if (!userToken) {
      // 没有用户token，跳转到登录页面
      logService.log('应用启动，没有用户token，跳转到登录页面')
      router.push('/login')
      return
    }

    try {
      // 凭证校验与登录态装配（含 token 落地、取空间、setUser 的顺序）都在 useLogin 内统一维护
      await loginWithToken(userToken)

      // 自动登录成功：加载消息列 Tab。面板开合/激活状态仅按本标签页会话（sessionStorage）恢复——
      // 上次会话残留的 localStorage 不再生效，新会话一律不展开面板
      secondaryPanelStore.loadTabs({ restoreOpen: true })

      logService.log('应用启动，用户登录成功')
    } catch (error) {
      logService.error(error)
      // 自动登录失败：本地 user/token 已失效（服务重启/密钥更换/token 过期）。
      // 必须先清空陈旧登录态：否则停留在登录页重新登录同账号时 uid 不变
      logService.log('应用启动，自动登录失败，清除失效登录态')
      loginUserStore.logout()
      router.push('/login')
    }
  })

  // 应用卸载时清理连接
  onUnmounted(() => {
    logService.log('应用卸载，清理 WebSocket 连接')
    websocketStore.disconnect()
  })
</script>

<style scoped lang="less"></style>
