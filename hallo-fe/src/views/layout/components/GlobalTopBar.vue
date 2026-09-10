<template>
  <!-- ===== 全宽顶部栏 ===== -->
  <div class="global-topbar">
    <!-- 左侧：会话 / 通讯录 切换（当前先隐藏，默认显示通讯录；恢复时改为 true） -->
    <div class="topbar-side topbar-side--left">
      <div v-if="modeSwitchVisible" class="topbar-mode-switch">
        <button
          class="mode-btn"
          :class="{ 'mode-btn--active': sidebarMode === 'conversations' }"
          title="会话列表"
          @click="emit('update:sidebarMode', 'conversations')"
        >
          <v-icon icon="mdi-forum" size="16" />
          <span>会话</span>
        </button>
        <button
          class="mode-btn"
          :class="{ 'mode-btn--active': sidebarMode === 'contacts' }"
          title="通讯录"
          @click="emit('update:sidebarMode', 'contacts')"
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
      <!-- 通知入口独立成组件，避免顶栏继续承担通知状态与弹层逻辑 -->
      <TopBarNotification />

      <!-- 用户卡片：头像 + 昵称 + 心情 -->
      <div class="topbar-user" @click="emit('open-signature')" title="设置心情配方">
        <div class="topbar-avatar-wrap" @click.stop="emit('open-avatar')" title="修改头像">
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
          <button type="button" class="topbar-menu-item" @click="secondaryPanelStore.openPanel()">
            <v-icon icon="mdi-dock-right" size="15" class="topbar-menu-icon" />
            <span>打开侧面板</span>
          </button>
          <button type="button" class="topbar-menu-item" @click="emit('open-theme')">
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
          <button type="button" class="topbar-menu-item" @click="emit('open-password')">
            <v-icon icon="mdi-lock-reset" size="15" class="topbar-menu-icon" />
            <span>修改密码</span>
          </button>
          <button type="button" class="topbar-menu-item" @click="handleLogout">
            <v-icon icon="mdi-logout" size="15" class="topbar-menu-icon" />
            <span>退出登录</span>
          </button>
        </div>
      </v-menu>
    </div>
  </div>
</template>

<script setup lang="ts">
  import { useContactSearch } from '@/composables/useContactSearch'
import { UserRoleEnum } from '@/enums/userEnum'
import { useLoginUserStore } from '@/stores/loginUserStore'
import { useSecondaryPanelStore } from '@/stores/secondaryPanelStore'
import { resolveAvatarUrl } from '@/utils/avatarUtil'
import colorService from '@/utils/toolUtil'
import { storeToRefs } from 'pinia'
  import { computed } from 'vue'
  import { useRouter } from 'vue-router'
  import TopBarNotification from '@/views/layout/components/TopBarNotification.vue'

  withDefaults(
    defineProps<{
      /** 会话/通讯录 切换是否可见（当前隐藏；恢复时改为 true 即可） */
      modeSwitchVisible?: boolean
      /** 侧边栏展示模式：会话 / 通讯录 */
      sidebarMode?: 'conversations' | 'contacts'
    }>(),
    {
      modeSwitchVisible: false,
      sidebarMode: 'contacts',
    }
  )

  const emit = defineEmits<{
    'update:sidebarMode': [mode: 'conversations' | 'contacts']
    'open-avatar': []
    'open-signature': []
    'open-theme': []
    'open-password': []
  }>()

  const loginUserStore = useLoginUserStore()
  const { user: loginUser } = storeToRefs(loginUserStore)
  const secondaryPanelStore = useSecondaryPanelStore()
  const router = useRouter()

  // 右上角头像状态点颜色：与通讯录/会话列表一致（基于用户状态）
  const selfStatusColor = computed(() => {
    if (!loginUser.value) return '#a1a1a1'
    return colorService.getStatusColor(loginUser.value)
  })

  // ===== 搜索联系人（与通讯录列表共享关键词） =====
  const { keyword: searchKeyword } = useContactSearch()

  // ===== 用户操作 =====
  const handleGoSystem = () => {
    const route = router.resolve('/system')
    window.open(route.href, '_blank')
  }

  const handleLogout = () => {
    loginUserStore.logout()
    router.push('/login')
  }
</script>

<style lang="less" scoped>
  // ===== 全宽顶部栏（背景随主题色联动） =====
  .global-topbar {
    position: relative;
    display: flex;
    align-items: center;
    height: 48px;
    padding: 0 10px;
    gap: 8px;
    // 淡雅底：主题色掺 60% 灰，配方统一见 global.less 的 --panel-tint-bg
    // （不支持 color-mix 的浏览器退到低透明主题色底）
    background-color: rgba(var(--v-theme-primary), 0.3);
    background: var(--panel-tint-bg);
    flex-shrink: 0;
    z-index: 20;
    overflow: hidden;
    // 明暗切换时背景/边框平滑过渡
    transition:
      background-color 0.3s ease,
      border-color 0.3s ease;
  }

  // 鲜艳模式（关闭混色）：纯主题色底，图标反色保证可见（仅白天；黑天下顶栏为近黑，见下方 .v-theme--dark）
  // 整树翻转 --v-theme-on-surface，让用户卡片/分隔线等基于 on-surface 的文字自动反色
  html.theme-vivid:not(.theme-dark) .global-topbar {
    background: rgb(var(--v-theme-primary));
    --v-theme-on-surface: var(--theme-vivid-on-surface);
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

  // 鲜艳模式（关闭混色）：纯主题色底，图标反色保证可见
  html.theme-vivid:not(.theme-dark) .global-topbar .topbar-btn {
    color: rgb(var(--theme-vivid-on-surface)) !important;
  }

  // 鲜艳模式：中间搜索框 / 左侧会话切换胶囊为浅色底，内部文字需局部翻转回深色（否则整树反白后白字白底）
  html.theme-vivid:not(.theme-dark) .global-topbar .topbar-search,
  html.theme-vivid:not(.theme-dark) .global-topbar .topbar-mode-switch {
    --v-theme-on-surface: 33, 33, 33;
  }

  html.theme-vivid .global-topbar .topbar-user:hover {
    background: rgba(255, 255, 255, 0.12);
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

  // ===== 黑天模式：顶栏近黑底 + 细浅边框（Vuetify 切 dark 时 <v-app> 根带 .v-theme--dark） =====
  .v-theme--dark .global-topbar {
    background: rgb(var(--v-theme-background));
    border-bottom: 1px solid rgba(255, 255, 255, 0.08);
  }
</style>
