<template>
  <div class="h-100 d-flex flex-column">
    <NotificationBanner />
    <!-- ===== 全宽顶部栏 ===== -->
    <GlobalTopBar
      :mode-switch-visible="modeSwitchVisible"
      :sidebar-mode="sidebarMode"
      @update:sidebar-mode="sidebarMode = $event"
      @open-avatar="avatarDialogVisible = true"
      @open-signature="signatureDialogVisible = true"
      @open-theme="themeDialogVisible = true"
      @open-password="passwordDialogVisible = true"
    />

    <!-- ===== 主体：侧边栏 + 聊天区 ===== -->
    <v-layout class="flex-grow-1">
      <v-navigation-drawer permanent :width="drawerWidth" class="left-panel">
        <v-container fluid class="h-100 pa-0 d-flex flex-column">
          <!-- 会话列表 / 通讯录 切换展示（当前默认通讯录，会话列表隐藏时不挂载） -->
          <ConversationListView
            v-if="sidebarMode === 'conversations'"
            class="h-100 d-flex flex-column"
          />
          <router-view v-else name="contactList" class="h-100 d-flex flex-column" />
        </v-container>
        <div class="drawer-resize-handle" @mousedown="startResize"></div>
      </v-navigation-drawer>

      <v-main>
        <!-- 主聊天区 + 右侧副会话面板（可拖动分割线） -->
        <div class="h-100 d-flex">
          <div class="main-chat-area flex-1-1-0 overflow-hidden" style="min-width: 320px">
            <router-view name="chat" />
          </div>
          <!-- 拖拽手柄 + 侧面板：各自包 <Transition>，开/关做宽度过渡（平滑伸缩不卡顿）；
               过渡仅 enter/leave 期间生效，不影响拖拽热路径的即时改宽 -->
          <Transition name="panel-expand">
            <div
              v-if="secondaryPanelStore.isOpen"
              class="panel-resize-handle"
              @mousedown="startPanelResize"
            ></div>
          </Transition>
          <Transition name="panel-expand">
            <SecondaryPanelView
              v-if="secondaryPanelStore.isOpen"
              ref="panelRef"
              :style="{ width: secondaryPanelStore.width + 'px' }"
              class="flex-shrink-0 flex-grow-0"
            />
          </Transition>
        </div>
      </v-main>
    </v-layout>

    <!-- 头像选择 -->
    <AvatarPickerDialog
      v-model="avatarDialogVisible"
      :current-avatar="loginUser?.avatar"
      @select="handleAvatarSelect"
    />

    <!-- 编辑心情 / 个性签名 -->
    <SignatureDialog
      v-model="signatureDialogVisible"
      :current-signature="loginUser?.personalSignature"
      :current-personal-status="loginUser?.personalStatus"
      @success="handleSignatureUpdated"
    />

    <!-- 主题（白天/黑天 + 主题色） -->
    <ThemeDialog v-model="themeDialogVisible" />

    <!-- 修改密码 -->
    <ChangePasswordDialog v-model="passwordDialogVisible" />

    <!-- 语音通话（来电 / 呼叫中 / 通话中小窗） -->
    <VoiceCallDialog />

    <!-- 屏幕分享（邀请 / 分享中 / 观看中） -->
    <ScreenShareDialog />
  </div>
</template>

<script lang="ts" setup>
  import { useToast } from '@/composables/useToast'
  import userService from '@/services/userService'
  import { useLoginUserStore } from '@/stores/loginUserStore'
  import { useSecondaryPanelStore } from '@/stores/secondaryPanelStore'
  import type { User } from '@/types/user'
  import VoiceCallDialog from '@/views/layout/components/VoiceCallDialog.vue'
  import ScreenShareDialog from '@/views/layout/components/ScreenShareDialog.vue'
  import GlobalTopBar from '@/views/layout/components/GlobalTopBar.vue'
  import NotificationBanner from '@/views/layout/components/NotificationBanner.vue'
  import SecondaryPanelView from '@/views/layout/components/SecondaryPanelView.vue'
  import ThemeDialog from '@/views/layout/components/ThemeDialog.vue'
  import ConversationListView from '@/views/sidebar/ConversationListView.vue'
  import AvatarPickerDialog from '@/components/AvatarPickerDialog.vue'
  import SignatureDialog from '@/views/user/components/SignatureDialog.vue'
  import ChangePasswordDialog from '@/views/user/components/ChangePasswordDialog.vue'
  import { storeToRefs } from 'pinia'
  import { onMounted, onUnmounted, ref } from 'vue'

  const secondaryPanelStore = useSecondaryPanelStore()

  const PANEL_MIN_WIDTH = 280

  let isPanelResizing = false
  // 拖拽热路径共享状态：绕过 Vue 渲染，仅改面板 DOM style，mouseup 时才写回 store
  let lastPanelWidth = 0
  let pendingPanelWidth = 0
  let panelRafId: number | null = null

  // 主面板（主聊天区）最小宽度：与模板 style min-width 一致，副面板拖宽时主区不被挤没
  const MAIN_AREA_MIN_WIDTH = 320
  // 面板拖拽手柄宽度（与 .panel-resize-handle 一致）
  const RESIZE_HANDLE_WIDTH = 4

  const panelRef = ref<InstanceType<typeof SecondaryPanelView>>()

  // 动态上限 = min(视口宽 3/4, 视口 - 抽屉 - 主区最小宽 - 手柄)：
  //   不再用固定 560 封顶（窗口较大时面板应能拖到接近主区，而非被 560 挡住）；
  //   窗口较小时占宽受限，右缘不溢出视口且主区保底
  //   拖拽结束与窗口 resize 收敛共用
  const calcAvailMax = () =>
    Math.min(
      window.innerWidth * 0.75,
      window.innerWidth - drawerWidth.value - MAIN_AREA_MIN_WIDTH - RESIZE_HANDLE_WIDTH
    )

  const startPanelResize = (e: MouseEvent) => {
    isPanelResizing = true
    const startX = e.clientX
    const startWidth = secondaryPanelStore.width
    lastPanelWidth = startWidth
    // 面板元素：拖拽热路径直接改 DOM style（绕过 Vue 响应式渲染，避免每帧全量 patch）
    const panelEl = panelRef.value?.$el as HTMLElement | undefined
    // 拖拽开始移除窗口 resize 遗留的宽度过渡：宽度即时跟随鼠标，不滞后
    if (panelEl) {
      panelEl.style.transition = ''
    }

    // 应用宽度：拖拽中仅改 DOM 内联样式，不写 store（不触发 Vue 渲染）
    const applyWidth = (target: number) => {
      const w = Math.max(PANEL_MIN_WIDTH, Math.min(calcAvailMax(), target))
      lastPanelWidth = w
      if (panelEl) {
        panelEl.style.width = `${w}px`
      }
    }

    // rAF 合并：mousemove 频率高于屏幕刷新率，每帧只布局一次
    const onMove = (ev: MouseEvent) => {
      if (!isPanelResizing) return
      // 向左拖 = 面板变宽（与左侧抽屉拖动方向相反）
      pendingPanelWidth = startWidth + (startX - ev.clientX)
      if (panelRafId == null) {
        panelRafId = requestAnimationFrame(() => {
          panelRafId = null
          applyWidth(pendingPanelWidth)
        })
      }
    }

    const onUp = () => {
      isPanelResizing = false
      document.removeEventListener('mousemove', onMove)
      document.removeEventListener('mouseup', onUp)
      document.body.style.cursor = ''
      document.body.style.userSelect = ''
      if (panelRafId != null) {
        cancelAnimationFrame(panelRafId)
        panelRafId = null
      }
      // 结束拖拽：最终宽度写回 store（触发 Vue 渲染同步 + 持久化），与 DOM 内联样式一致
      secondaryPanelStore.setPanelWidth(lastPanelWidth, calcAvailMax())
    }

    document.addEventListener('mousemove', onMove)
    document.addEventListener('mouseup', onUp)
    document.body.style.cursor = 'col-resize'
    document.body.style.userSelect = 'none'
    e.preventDefault()
  }

  // ===== 窗口 resize：面板宽度自适应 =====
  // 面板宽度是固定 store 值，窗口变窄时不收敛会被挤出视口（右缘裁掉头部按钮）；
  // 这里在面板宽超出可用上限时 clamp 到上限。为避免宽度突变抖动，期间给面板元素
  // 临时加 width 过渡（约 0.2s），过渡在定时器后移除——不影响拖拽（拖拽开始即清空过渡）
  let panelResizeTransitionTimer: ReturnType<typeof setTimeout> | null = null

  const onWindowResize = () => {
    const max = calcAvailMax()
    if (!secondaryPanelStore.isOpen || secondaryPanelStore.width <= max) return
    const panelEl = panelRef.value?.$el as HTMLElement | undefined
    if (panelEl) {
      panelEl.style.transition = 'width 0.2s ease'
      if (panelResizeTransitionTimer) {
        clearTimeout(panelResizeTransitionTimer)
      }
      panelResizeTransitionTimer = setTimeout(() => {
        panelEl.style.transition = ''
        panelResizeTransitionTimer = null
      }, 260)
    }
    secondaryPanelStore.setPanelWidth(max, max)
  }

  const loginUserStore = useLoginUserStore()
  const { user: loginUser } = storeToRefs(loginUserStore)
  const toast = useToast()

  // 侧边栏展示模式：会话 / 通讯录（默认通讯录）
  const sidebarMode = ref<'conversations' | 'contacts'>('contacts')
  // 会话/通讯录切换当前先隐藏；后续需要恢复时改为 true 即可
  const modeSwitchVisible = ref(false)
  const avatarDialogVisible = ref(false)
  const signatureDialogVisible = ref(false)
  const themeDialogVisible = ref(false)
  const passwordDialogVisible = ref(false)

  // ===== 侧边栏拖拽调整宽度 =====
  const MIN_WIDTH = 220
  const MAX_WIDTH = 400
  const drawerWidth = ref(260)

  let isResizing = false

  const startResize = (e: MouseEvent) => {
    isResizing = true
    document.addEventListener('mousemove', onMouseMove)
    document.addEventListener('mouseup', stopResize)
    document.body.style.cursor = 'col-resize'
    document.body.style.userSelect = 'none'
    e.preventDefault()
  }

  const onMouseMove = (e: MouseEvent) => {
    if (!isResizing) return
    const newWidth = Math.min(MAX_WIDTH, Math.max(MIN_WIDTH, e.clientX))
    drawerWidth.value = newWidth
  }

  const stopResize = () => {
    isResizing = false
    document.removeEventListener('mousemove', onMouseMove)
    document.removeEventListener('mouseup', stopResize)
    document.body.style.cursor = ''
    document.body.style.userSelect = ''
  }

  // ===== 用户操作 =====
  const handleAvatarSelect = async (selection: string | File) => {
    try {
      const updatedUser =
        selection instanceof File
          ? await userService.uploadAvatar(selection, loginUserStore.user?.avatar)
          : await userService.updateAvatar(selection)
      if (loginUserStore.user) {
        loginUserStore.setUser({ ...loginUserStore.user, avatar: updatedUser.avatar })
      }
    } catch (error: any) {
      toast.error(error?.message || '头像更新失败')
    }
  }

  const handleSignatureUpdated = (updatedUser: User) => {
    if (loginUserStore.user) {
      loginUserStore.setUser({
        ...loginUserStore.user,
        personalSignature: updatedUser.personalSignature,
        personalStatus: updatedUser.personalStatus,
      })
    }
  }

  // 后台预加载 ChatView，首次点击进入聊天时无需等待网络请求
  onMounted(() => {
    import('@/views/chat/ChatView.vue')
    window.addEventListener('resize', onWindowResize)
  })

  onUnmounted(() => {
    stopResize()
    window.removeEventListener('resize', onWindowResize)
    if (panelResizeTransitionTimer) {
      clearTimeout(panelResizeTransitionTimer)
      panelResizeTransitionTimer = null
    }
  })
</script>

<style lang="less" scoped>
  // ===== 侧边栏（背景随主题色联动：白天浅底 / 黑夜深底） =====
  .left-panel {
    // 淡雅底：主题色掺 60% 灰，配方统一见 global.less 的 --panel-tint-bg
    // （不支持 color-mix 的浏览器退到低透明主题色底）
    background-color: rgba(var(--v-theme-primary), 0.3);
    background: var(--panel-tint-bg) !important;
    border-right: 1px solid rgba(var(--v-theme-primary), 0.08) !important;
    // 明暗切换时背景/边框平滑过渡
    transition:
      background-color 0.3s ease,
      border-color 0.3s ease;
  }

  // 鲜艳模式（关闭混色）：纯主题色底（仅白天；黑天下面板恒为近黑，见下方 .v-theme--dark）
  // 整树翻转 --v-theme-on-surface，让通讯录/会话列表等所有基于 on-surface 的文字自动反色
  html.theme-vivid:not(.theme-dark) .left-panel {
    background: rgb(var(--v-theme-primary)) !important;
    border-right: 1px solid rgba(var(--v-theme-primary), 0.25) !important;
    --v-theme-on-surface: var(--theme-vivid-on-surface);
  }

  .main-chat-area {
    min-width: 0;
  }

  // ===== 修复拖宽侧边栏时聊天面板滞后/重叠 =====
  // v-main 默认带 0.2s transition，会对其 padding-left（--v-layout-left）做补间；
  // 而 .left-panel 已把抽屉自身的 width 过渡覆盖为即时（仅保留背景/边框过渡），
  // 于是拖拽时抽屉宽度即时变化、聊天面板却延迟 0.2s 跟随，造成短暂重叠。
  // 这里去掉 v-main 的过渡，让 padding-left 与抽屉宽度同步即时变化，实现实时拖动。
  :deep(.v-main) {
    transition: none;
  }

  .panel-resize-handle {
    width: 4px;
    cursor: col-resize;
    flex-shrink: 0;
    z-index: 10;

    &:hover {
      background-color: rgba(var(--v-theme-on-surface), 0.12);
    }
  }

  // 侧面板开/关平滑伸缩：宽度 0 ↔ 目标宽（主区 flex 同步让位）。
  // 仅 Transition 期间应用（class 随过渡增删），拖拽改宽时无过渡、即时跟手
  .panel-expand-enter-active,
  .panel-expand-leave-active {
    transition: width 0.24s ease;
    overflow: hidden;
  }

  .panel-expand-enter-from,
  .panel-expand-leave-to {
    width: 0 !important;
    overflow: hidden;
  }

  .drawer-resize-handle {
    position: absolute;
    top: 0;
    right: 0;
    width: 4px;
    height: 100%;
    cursor: col-resize;
    z-index: 10;

    &:hover {
      background-color: rgba(var(--v-theme-on-surface), 0.12);
    }
  }

  // ===== 黑天模式：侧边栏近黑底 + 细浅边框（Vuetify 切 dark 时 <v-app> 根带 .v-theme--dark） =====
  .v-theme--dark .left-panel {
    background: rgb(var(--v-theme-background)) !important;
    border-right: 1px solid rgba(255, 255, 255, 0.08) !important;
  }
</style>
