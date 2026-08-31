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

      <!-- 右侧：用户卡片 / 菜单 -->
      <div class="topbar-side topbar-side--right">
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
              title="菜单"
            ></v-btn>
          </template>
          <div class="topbar-menu">
            <button type="button" class="topbar-menu-item" @click="themeDialogVisible = true">
              <v-icon icon="mdi-theme-light-dark" size="15" class="topbar-menu-icon" />
              <span>主题</span>
            </button>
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
          <div class="main-chat-area flex-1-1-0 overflow-hidden" style="min-width: 320px">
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

    <!-- 主题（白天/黑天 + 主题色） -->
    <ThemeDialog v-model="themeDialogVisible" />

    <!-- 语音通话（来电 / 呼叫中 / 通话中小窗） -->
    <VoiceCallDialog />
    <<<<<<< HEAD

    <!-- 屏幕分享（邀请 / 分享中 / 观看中） -->
    <ScreenShareDialog />
    ======= >>>>>>> main
  </div>
</template>

<script lang="ts" setup>
  import { useContactSearch } from '@/composables/useContactSearch'
  import { UserRoleEnum } from '@/enums/userEnum'
  import { useLoginUserStore } from '@/stores/loginUserStore'
  import { useSecondaryPanelStore } from '@/stores/secondaryPanelStore'
  import type { User } from '@/types/user'
  import { resolveAvatarUrl } from '@/utils/avatarUtil'
  import colorService from '@/utils/toolUtil'
  import ScreenShareDialog from '@/views/chat/components/ScreenShareDialog.vue'
  import VoiceCallDialog from '@/views/chat/components/VoiceCallDialog.vue'
  import ConversationListView from '@/views/chat/ConversationListView.vue'
  import NotificationBanner from '@/views/layout/components/NotificationBanner.vue'
  import SecondaryPanelView from '@/views/layout/components/SecondaryPanelView.vue'
  import ThemeDialog from '@/views/layout/components/ThemeDialog.vue'
  import AvatarPickerDialog from '@/views/user/components/AvatarPickerDialog.vue'
  import SignatureDialog from '@/views/user/components/SignatureDialog.vue'
  import { storeToRefs } from 'pinia'
  import { computed, onMounted, onUnmounted, ref } from 'vue'
  import { useRouter } from 'vue-router'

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
  const themeDialogVisible = ref(false)

  // 右上角头像状态点颜色：与通讯录/会话列表一致（基于用户状态）
  const selfStatusColor = computed(() => {
    if (!loginUser.value) return '#a1a1a1'
    return colorService.getStatusColor(loginUser.value)
  })

  // ===== 搜索联系人（与通讯录列表共享关键词） =====
  const { keyword: searchKeyword } = useContactSearch()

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
    import('@/views/chat/ChatView.vue')
  })

  onUnmounted(() => {
    stopResize()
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
    // 去掉渐变，改为纯色底；复古：加深(不透明度 0.5) + 掺入 60% 灰，降低明亮度与饱和度
    background: color-mix(
      in srgb,
      rgba(var(--v-theme-primary), 0.5) 40%,
      rgba(128, 128, 128, 0.5) 60%
    );
    flex-shrink: 0;
    z-index: 20;
    overflow: hidden;
    // 明暗切换时背景/边框平滑过渡
    transition:
      background-color 0.3s ease,
      border-color 0.3s ease;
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

  .topbar-sep {
    width: 1px;
    height: 22px;
    background: rgba(var(--v-theme-on-surface), 0.12);
    margin: 0 4px;
    flex-shrink: 0;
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
    background: color-mix(
      in srgb,
      rgba(var(--v-theme-primary), 0.5) 40%,
      rgba(128, 128, 128, 0.5) 60%
    ) !important;
    border-right: 1px solid rgba(var(--v-theme-primary), 0.08) !important;
    // 明暗切换时背景/边框平滑过渡
    transition:
      background-color 0.3s ease,
      border-color 0.3s ease;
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

  // ===== 黑天模式：顶栏/侧边栏近黑底 + 细浅边框（Vuetify 切 dark 时 <v-app> 根带 .v-theme--dark） =====
  .v-theme--dark .global-topbar {
    background: rgb(var(--v-theme-background));
    border-bottom: 1px solid rgba(255, 255, 255, 0.08);
  }

  .v-theme--dark .left-panel {
    background: rgb(var(--v-theme-background)) !important;
    border-right: 1px solid rgba(255, 255, 255, 0.08) !important;
  }

  // ===== 选中黑色主题色时：顶栏/侧边栏 50% 不透明度黑，内部文字反白 =====
  // （主题色为 #000000 时 <html> 上有 .theme-black 类，见 useTheme.ts）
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
