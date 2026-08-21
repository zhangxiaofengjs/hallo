<template>
  <div class="h-100 d-flex flex-column">
    <NotificationBanner />
    <!-- ===== 全宽顶部栏 ===== -->
    <div class="global-topbar">
      <!-- 左侧：会话 / 通讯录 切换（当前先隐藏，默认显示通讯录；恢复时改为 true） -->
      <div class="topbar-side topbar-side--left">
        <div v-if="modeSwitchVisible" class="topbar-mode-switch">
          <button
            class="mode-btn"
            :class="{ 'mode-btn--active': sidebarMode === 'conversations' }"
            title="会话列表"
            @click="sidebarMode = 'conversations'"
          >
            <v-icon icon="mdi-forum" size="16" />
            <span>会话</span>
          </button>
          <button
            class="mode-btn"
            :class="{ 'mode-btn--active': sidebarMode === 'contacts' }"
            title="通讯录"
            @click="sidebarMode = 'contacts'"
          >
            <v-icon icon="mdi-account-group" size="16" />
            <span>通讯录</span>
          </button>
        </div>
      </div>

      <!-- 中间：搜索框（过滤通讯录联系人） -->
      <div class="topbar-search">
        <v-icon icon="mdi-magnify" size="18" class="topbar-search-icon" />
        <input
          v-model="searchKeyword"
          type="text"
          class="topbar-search-input"
          placeholder="搜索联系人"
          @keydown.esc="searchKeyword = ''"
        />
        <v-icon
          v-if="searchKeyword"
          icon="mdi-close-circle"
          size="16"
          class="topbar-search-clear"
          @click="searchKeyword = ''"
        />
      </div>

      <!-- 右侧：时间 / 主题色 / 用户卡片 / 菜单 -->
      <div class="topbar-side topbar-side--right">
        <!-- 当前时间 -->
        <div class="topbar-clock" :title="fullDate">
          <span class="clock-digit">{{ nowHours }}</span>
          <span class="clock-colon">:</span>
          <span class="clock-digit">{{ nowMinutes }}</span>
        </div>

        <div class="topbar-sep"></div>

        <!-- 主题色 -->
        <v-menu location="bottom end" :close-on-content-click="true">
          <template v-slot:activator="{ props: menuProps }">
            <v-btn
              v-bind="menuProps"
              icon="mdi-palette-outline"
              size="34"
              variant="text"
              density="comfortable"
              class="topbar-btn"
              title="主题色"
            ></v-btn>
          </template>
          <v-card class="theme-picker" width="220">
            <div class="theme-picker-title">主题色</div>
            <div class="theme-picker-grid">
              <div
                v-for="color in themeColors"
                :key="color"
                class="theme-swatch"
                :class="{ 'theme-swatch--active': primaryColor === color }"
                :style="{ background: color }"
                @click="handleThemeColor(color)"
              >
                <v-icon v-if="primaryColor === color" icon="mdi-check" size="14" color="white" />
              </div>
            </div>
            <v-divider class="theme-picker-divider"></v-divider>
            <div class="theme-mode-row">
              <button
                class="theme-mode-btn"
                :class="{ 'theme-mode-btn--active': !isDark }"
                @click="setThemeMode('light')"
              >
                <v-icon icon="mdi-white-balance-sunny" size="15" />
                <span>白天</span>
              </button>
              <button
                class="theme-mode-btn"
                :class="{ 'theme-mode-btn--active': isDark }"
                @click="setThemeMode('dark')"
              >
                <v-icon icon="mdi-weather-night" size="15" />
                <span>黑夜</span>
              </button>
            </div>
          </v-card>
        </v-menu>

        <div class="topbar-sep"></div>

        <!-- 用户卡片：头像 + 昵称 + 心情 -->
        <div class="topbar-user" @click="signatureDialogVisible = true" title="设置心情配方">
          <div class="topbar-avatar-wrap" @click.stop="avatarDialogVisible = true" title="修改头像">
            <v-badge
              dot
              :color="selfStatusColor"
              location="bottom right"
              offset-x="-2"
              offset-y="0"
            >
              <v-avatar
                size="36"
                :color="colorService.getAvatarColor(loginUser?.uid ?? '')"
                :text="loginUser?.nickname?.substring(0, 1) || ''"
                :image="loginUser?.avatar ? resolveAvatarUrl(loginUser.avatar) : undefined"
                class="topbar-avatar"
              ></v-avatar>
            </v-badge>
          </div>
          <div class="topbar-user-meta">
            <div class="topbar-user-name">{{ loginUser?.nickname }}</div>
            <div class="topbar-user-status">
              <span v-if="loginUser?.personalStatus" class="topbar-user-status-emoji">
                {{ loginUser.personalStatus }}
              </span>
              <span
                class="topbar-user-status-text"
                :class="{
                  'topbar-user-status-placeholder':
                    !loginUser?.personalSignature && !loginUser?.personalStatus,
                }"
              >
                {{
                  loginUser?.personalSignature || (loginUser?.personalStatus ? '' : '说点什么吧...')
                }}
              </span>
            </div>
          </div>
        </div>

        <div class="topbar-sep"></div>

        <!-- 齿轮菜单 -->
        <v-menu location="bottom end" :close-on-content-click="true">
          <template v-slot:activator="{ props: menuProps }">
            <v-btn
              v-bind="menuProps"
              icon="mdi-dots-vertical"
              size="34"
              variant="text"
              density="comfortable"
              class="topbar-btn"
              title="设置"
            ></v-btn>
          </template>
          <div class="topbar-menu">
            <button
              v-if="loginUser?.role === UserRoleEnum.ADMIN"
              type="button"
              class="topbar-menu-item"
              @click="handleGoSystem"
            >
              <v-icon icon="mdi-shield-account" size="15" class="topbar-menu-icon" />
              <span>后台管理</span>
            </button>
            <button type="button" class="topbar-menu-item" @click="handleLogout">
              <v-icon icon="mdi-logout" size="15" class="topbar-menu-icon" />
              <span>退出登录</span>
            </button>
          </div>
        </v-menu>
      </div>
    </div>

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
          <div
            class="main-chat-area flex-1-1-0 overflow-hidden"
            style="min-width: 320px">
            <router-view name="chat" />
          </div>
          <div
            v-if="secondaryPanelStore.isOpen"
            class="panel-resize-handle"
            @mousedown="startPanelResize"
          ></div>
          <SecondaryPanelView
            v-if="secondaryPanelStore.isOpen"
            ref="panelRef"
            :style="{ width: secondaryPanelStore.width + 'px' }"
            class="flex-shrink-0 flex-grow-0"
          />
        </div>
      </v-main>
    </v-layout>

    <!-- 头像选择 -->
    <AvatarPickerDialog
      v-model="avatarDialogVisible"
      :current-avatar="loginUser?.avatar"
      @success="handleAvatarUpdated"
    />

    <!-- 编辑心情 / 个性签名 -->
    <SignatureDialog
      v-model="signatureDialogVisible"
      :current-signature="loginUser?.personalSignature"
      :current-personal-status="loginUser?.personalStatus"
      @success="handleSignatureUpdated"
    />
  </div>
</template>

<script lang="ts" setup>
  import { useContactSearch } from '@/composables/useContactSearch'
  import { useTheme } from '@/composables/useTheme'
  import { UserRoleEnum } from '@/enums/userEnum'
  import { useLoginUserStore } from '@/stores/loginUserStore'
  import { useSecondaryPanelStore } from '@/stores/secondaryPanelStore'
  import type { User } from '@/types/user'
  import { resolveAvatarUrl } from '@/utils/avatarUtil'
  import colorService from '@/utils/toolUtil'
  import ConversationListView from '@/views/chat/ConversationListView.vue'
  import NotificationBanner from '@/views/layout/components/NotificationBanner.vue'
  import AvatarPickerDialog from '@/views/user/components/AvatarPickerDialog.vue'
  import SignatureDialog from '@/views/user/components/SignatureDialog.vue'
  import { storeToRefs } from 'pinia'
  import { computed, onMounted, onUnmounted, ref } from 'vue'
  import { useRouter } from 'vue-router'
  import SecondaryPanelView from '@/views/layout/components/SecondaryPanelView.vue'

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

  const startPanelResize = (e: MouseEvent) => {
    isPanelResizing = true
    const startX = e.clientX
    const startWidth = secondaryPanelStore.width
    lastPanelWidth = startWidth
    // 面板元素：拖拽热路径直接改 DOM style（绕过 Vue 响应式渲染，避免每帧全量 patch）
    const panelEl = panelRef.value?.$el as HTMLElement | undefined

    // 动态上限 = min(视口宽 3/4, 视口 - 抽屉 - 主区最小宽 - 手柄)：
    //   不再用固定 560 封顶（窗口较大时面板应能拖到接近主区，而非被 560 挡住）；
    //   窗口较小时占宽受限，右缘不溢出视口且主区保底
    const calcAvailMax = () =>
      Math.min(
        window.innerWidth * 0.75,
        window.innerWidth - drawerWidth.value - MAIN_AREA_MIN_WIDTH - RESIZE_HANDLE_WIDTH
      )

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

  const loginUserStore = useLoginUserStore()
  const { user: loginUser } = storeToRefs(loginUserStore)
  const router = useRouter()

  // 侧边栏展示模式：会话 / 通讯录（默认通讯录）
  const sidebarMode = ref<'conversations' | 'contacts'>('contacts')
  // 会话/通讯录切换当前先隐藏；后续需要恢复时改为 true 即可
  const modeSwitchVisible = ref(false)
  const avatarDialogVisible = ref(false)
  const signatureDialogVisible = ref(false)

  // 右上角头像状态点颜色：与通讯录/会话列表一致（基于用户状态）
  const selfStatusColor = computed(() => {
    if (!loginUser.value) return '#a1a1a1'
    return colorService.getStatusColor(loginUser.value)
  })

  // ===== 主题色 + 明暗模式 =====
  const {
    primaryColor,
    THEME_COLORS: themeColors,
    setPrimaryColor,
    isDark,
    setThemeMode,
  } = useTheme()
  const handleThemeColor = (color: string) => setPrimaryColor(color)

  // ===== 搜索联系人（与通讯录列表共享关键词） =====
  const { keyword: searchKeyword } = useContactSearch()

  // ===== 实时时钟 =====
  const pad = (n: number) => String(n).padStart(2, '0')
  const now = ref(new Date())
  const nowHours = computed(() => pad(now.value.getHours()))
  const nowMinutes = computed(() => pad(now.value.getMinutes()))
  const fullDate = computed(() => {
    const d = now.value
    const week = ['日', '一', '二', '三', '四', '五', '六']
    return `${d.getFullYear()}年${d.getMonth() + 1}月${d.getDate()}日 星期${week[d.getDay()]}`
  })
  let clockInterval: ReturnType<typeof setInterval>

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
  const handleGoSystem = () => {
    const route = router.resolve('/system')
    window.open(route.href, '_blank')
  }

  const handleLogout = () => {
    loginUserStore.logout()
    router.push('/login')
  }

  const handleAvatarUpdated = (updatedUser: User) => {
    if (loginUserStore.user) {
      loginUserStore.setUser({ ...loginUserStore.user, avatar: updatedUser.avatar })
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
    clockInterval = setInterval(() => {
      now.value = new Date()
    }, 1000)
    import('@/views/chat/ChatView.vue')
  })

  onUnmounted(() => {
    stopResize()
    clearInterval(clockInterval)
  })
</script>

<style lang="less" scoped>
  @import '@styles/variables.less';

  // ===== 全宽顶部栏（背景随主题色联动） =====
  .global-topbar {
    position: relative;
    display: flex;
    align-items: center;
    height: 48px;
    padding: 0 10px;
    gap: 8px;
    background: rgba(var(--v-theme-primary), 0.12);
    border-bottom: 1px solid rgba(var(--v-theme-primary), 0.14);
    flex-shrink: 0;
    z-index: 20;
    overflow: hidden;
  }

  // 黑夜主题：顶栏深色底（主题色深色），分割线提高对比度保证可见
  .v-theme--dark .global-topbar {
    background: rgba(var(--v-theme-primary), 0.26);
    border-bottom: 1px solid rgba(var(--v-theme-primary), 0.3);
  }

  // ---- 左右两侧弹性区：各占一半权重，让中间搜索框始终居中 ----
  .topbar-side {
    flex: 1 1 0;
    min-width: 0;
    display: flex;
    align-items: center;
    gap: 2px;
  }

  .topbar-side--right {
    justify-content: flex-end;
    min-width: max-content; // 防止内容被压缩裁剪，窗口变窄时优先压缩搜索框
  }

  // ---- 左侧：会话/通讯录切换 ----
  .topbar-mode-switch {
    display: flex;
    align-items: center;
    gap: 2px;
    padding: 3px;
    background: rgba(var(--v-theme-surface), 0.7);
    border-radius: 8px;
    flex-shrink: 0;
  }

  .mode-btn {
    display: flex;
    align-items: center;
    gap: 5px;
    padding: 5px 12px;
    border: none;
    background: transparent;
    border-radius: 6px;
    font-size: 13px;
    font-family: inherit;
    line-height: 1;
    color: rgba(var(--v-theme-on-surface), 0.6);
    cursor: pointer;
    transition: all 0.18s;
    user-select: none;

    &:hover {
      color: rgb(var(--v-theme-primary));
    }

    &--active {
      background: rgb(var(--v-theme-primary));
      color: #fff;
      font-weight: 600;
      box-shadow: 0 1px 3px rgba(0, 0, 0, 0.15);
    }
  }

  // ---- 中间：搜索框（仅布局；flex 伸缩，窗口变窄时优先压缩自身，不与两侧重叠） ----
  .topbar-search {
    flex: 0 1 auto;
    display: flex;
    align-items: center;
    gap: 6px;
    width: 38%;
    max-width: 420px;
    min-width: 120px;
    height: 32px;
    padding: 0 12px;
    background: rgba(var(--v-theme-surface), 0.85);
    border: 1px solid rgba(var(--v-theme-primary), 0.12);
    border-radius: 16px;
    box-sizing: border-box;
    transition:
      background-color 0.15s,
      border-color 0.15s,
      box-shadow 0.15s;

    &:focus-within {
      background: rgb(var(--v-theme-surface));
      border-color: rgb(var(--v-theme-primary));
      box-shadow: 0 0 0 3px rgba(var(--v-theme-primary), 0.15);
    }
  }

  // 黑夜主题：搜索框边框加深，黑底上更清晰
  .v-theme--dark .topbar-search {
    border-color: rgba(var(--v-theme-primary), 0.4);
  }

  .topbar-search-icon {
    flex-shrink: 0;
    color: rgba(var(--v-theme-on-surface), 0.45);
  }

  .topbar-search-input {
    flex: 1;
    min-width: 0;
    border: none;
    outline: none;
    background: transparent;
    color: rgba(var(--v-theme-on-surface), 0.85);
    font-size: 14px;
    line-height: 32px;
    font-family: inherit;
    padding: 0;
    margin: 0;

    &::placeholder {
      color: rgba(var(--v-theme-on-surface), 0.4);
      opacity: 1;
    }
  }

  .topbar-search-clear {
    flex-shrink: 0;
    cursor: pointer;
    color: rgba(var(--v-theme-on-surface), 0.45);
    transition: color 0.15s;

    &:hover {
      color: rgba(var(--v-theme-on-surface), 0.75);
    }
  }

  // ---- 右侧 ----
  // 主题色 / 设置 图标始终显示为主题色，hover 时轻微降低透明度作为反馈
  .topbar-btn {
    flex-shrink: 0;
    color: rgb(var(--v-theme-primary)) !important;

    &:hover {
      opacity: 0.85;
    }
  }

  // 选中黑色主题色时：顶栏为 50% 黑底，图标需反白保证可见
  html.theme-black .global-topbar .topbar-btn {
    color: #ffffff !important;
  }

  // ---- 设置菜单（自定义实现：不用 v-list，字号/间距/图标颜色完全可控）----
  .topbar-menu {
    min-width: 120px;
    padding: 4px 0;
    background: rgb(var(--v-theme-surface));
    border: 1px solid rgba(var(--v-theme-on-surface), 0.1);
    border-radius: 8px;
    box-shadow: 0 2px 10px rgba(0, 0, 0, 0.12);
    overflow: hidden;
  }

  .topbar-menu-item {
    display: flex;
    align-items: center;
    gap: 8px;
    width: 100%;
    padding: 7px 12px;
    border: none;
    background: transparent;
    font-size: 13px;
    line-height: 1.2;
    color: rgba(var(--v-theme-on-surface), 0.85);
    font-family: inherit;
    text-align: left;
    cursor: pointer;
    user-select: none;
    transition: background-color 0.15s;

    &:hover {
      background: rgba(var(--v-theme-on-surface), 0.08);
    }
  }

  .topbar-menu-icon {
    flex-shrink: 0;
    color: rgb(var(--v-theme-primary));
  }

  // 黑色主题色 + 黑夜模式：菜单浮层为深底，图标反白保证可见
  html.theme-black .v-theme--dark .topbar-menu-icon {
    color: #ffffff;
  }

  .topbar-sep {
    width: 1px;
    height: 22px;
    background: rgba(var(--v-theme-on-surface), 0.12);
    margin: 0 4px;
    flex-shrink: 0;
  }

  // 时间
  .topbar-clock {
    display: flex;
    align-items: center;
    gap: 1px;
    padding: 0 6px;
    font-family: 'SF Mono', 'Cascadia Code', Consolas, monospace;
    font-variant-numeric: tabular-nums;
    cursor: default;
    user-select: none;
    flex-shrink: 0;
  }

  .clock-digit {
    font-size: 14px;
    font-weight: 600;
    color: rgba(var(--v-theme-on-surface), 0.85);
    letter-spacing: 0.5px;
  }

  .clock-colon {
    font-size: 14px;
    font-weight: 600;
    color: rgba(var(--v-theme-on-surface), 0.45);
    animation: clock-blink 1s step-end infinite;
  }

  @keyframes clock-blink {
    0%,
    100% {
      opacity: 1;
    }
    50% {
      opacity: 0.3;
    }
  }

  // 主题色选择
  .theme-picker-title {
    font-size: 13px;
    font-weight: 600;
    color: rgba(var(--v-theme-on-surface), 0.6);
    padding: 12px 12px 6px;
  }

  .theme-picker-grid {
    display: grid;
    grid-template-columns: repeat(5, 1fr);
    gap: 8px;
    padding: 8px 12px 10px;
  }

  .theme-swatch {
    width: 28px;
    height: 28px;
    border-radius: 50%;
    cursor: pointer;
    display: flex;
    align-items: center;
    justify-content: center;
    border: 2px solid transparent;
    transition:
      transform 0.15s,
      border-color 0.15s;

    &:hover {
      transform: scale(1.12);
    }

    &--active {
      border-color: rgba(var(--v-theme-on-surface), 0.35);
    }
  }

  // 白天 / 黑夜 明暗主题切换
  .theme-picker-divider {
    margin: 0 12px 8px !important;
  }

  .theme-mode-row {
    display: flex;
    gap: 6px;
    padding: 0 12px 12px;
  }

  .theme-mode-btn {
    flex: 1;
    display: flex;
    align-items: center;
    justify-content: center;
    gap: 4px;
    padding: 6px 0;
    border: none;
    border-radius: 8px;
    background: rgba(var(--v-theme-on-surface), 0.06);
    color: rgba(var(--v-theme-on-surface), 0.6);
    font-size: 13px;
    font-family: inherit;
    line-height: 1;
    cursor: pointer;
    user-select: none;
    transition: all 0.15s;

    &:hover {
      background: rgba(var(--v-theme-on-surface), 0.1);
    }

    &--active {
      background: rgb(var(--v-theme-primary));
      color: #fff;
      font-weight: 600;
      box-shadow: 0 1px 3px rgba(0, 0, 0, 0.15);
    }
  }

  // 用户卡片：头像 + 昵称 + 心情
  .topbar-user {
    display: flex;
    align-items: center;
    gap: 8px;
    padding: 3px 6px;
    border-radius: 8px;
    cursor: pointer;
    transition: background-color 0.15s;
    flex-shrink: 0;

    &:hover {
      background: rgba(var(--v-theme-primary), 0.08);
    }
  }

  .topbar-avatar-wrap {
    display: flex;
    align-items: center;
    flex-shrink: 0;
    cursor: pointer;
    opacity: 0.9;
    transition: opacity 0.15s;

    &:hover {
      opacity: 1;
    }
  }

  .topbar-user-meta {
    min-width: 0;
    max-width: 150px;
  }

  .topbar-user-name {
    font-size: 13px;
    font-weight: 600;
    color: rgb(var(--v-theme-on-surface));
    line-height: 1.25;
    white-space: nowrap;
    overflow: hidden;
    text-overflow: ellipsis;
  }

  .topbar-user-status {
    display: flex;
    align-items: center;
    gap: 2px;
    margin-top: 5px;
    font-size: 12px;
    color: rgb(var(--v-theme-on-surface));
    line-height: 1.25;
    white-space: nowrap;
    overflow: hidden;
    text-overflow: ellipsis;
  }

  .topbar-user-status-emoji {
    flex-shrink: 0;
  }

  .topbar-user-status-text {
    color: rgba(var(--v-theme-on-surface), 0.55);
    overflow: hidden;
    text-overflow: ellipsis;
  }

  .topbar-user-status-placeholder {
    color: rgba(var(--v-theme-on-surface), 0.4);
  }

  // ===== 侧边栏（背景随主题色联动：白天浅底 / 黑夜深底） =====
  .left-panel {
    background: rgba(var(--v-theme-primary), 0.12) !important;
    border-right: 1px solid rgba(var(--v-theme-primary), 0.12) !important;
  }

  .v-theme--dark .left-panel {
    background: rgba(var(--v-theme-primary), 0.26) !important;
    border-right: 1px solid rgba(var(--v-theme-primary), 0.28) !important;
  }

  .main-chat-area {
    min-width: 0;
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

  // ===== 选中黑色主题色时：顶栏/侧边栏 50% 不透明度黑，内部文字反白 =====
  // （主题色为 #000000 时 <html> 上有 .theme-black 类，见 useTheme.ts）
  // 用 html. 前缀提高优先级，覆盖上方 .v-theme--dark 的同等特异性规则
  html.theme-black .global-topbar {
    background: rgba(0, 0, 0, 0.5);
    border-bottom: 1px solid rgba(255, 255, 255, 0.14);
    --v-theme-on-surface: 255, 255, 255;
  }

  // 顶栏搜索框：黑底上用深色胶囊 + 白字（避免白底白字）
  html.theme-black .global-topbar .topbar-search {
    background: rgba(255, 255, 255, 0.1);
    border-color: rgba(255, 255, 255, 0.18);

    &:focus-within {
      background: rgba(255, 255, 255, 0.16);
      border-color: #ffffff;
    }
  }

  html.theme-black .left-panel {
    background: rgba(0, 0, 0, 0.5) !important;
    border-right: 1px solid rgba(255, 255, 255, 0.14) !important;
    --v-theme-on-surface: 255, 255, 255;
  }
</style>
