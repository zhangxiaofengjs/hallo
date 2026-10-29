<template>
  <!-- ===== 全宽顶部栏 ===== -->
  <div class="global-topbar">
    <!-- 左侧：空间切换（各空间的好友/群组/消息互不相同，切换即换数据源） -->
    <div class="topbar-side topbar-side--left">
      <SpaceSwitcher />
    </div>

    <!-- 中间：全局搜索（输入即联想，下拉展示联系人 + 消息结果） -->
    <TopbarSearch />

    <!-- 右侧：用户卡片 / 菜单 -->
    <div class="topbar-side topbar-side--right">
      <!-- 通知入口独立成组件，避免顶栏继续承担通知状态与弹层逻辑 -->
      <TopBarNotification />

      <!-- 用户卡片：头像 + 昵称 + 心情 -->
      <div class="topbar-user" @click="openProfile" title="个人档案">
        <div class="topbar-avatar-wrap" @click.stop="openProfile" title="个人档案">
          <v-badge dot :color="selfStatusColor" location="bottom right" offset-x="-2" offset-y="0">
            <Avatar size="36" :text="loginUser?.nickname" :avatar="loginUser?.avatar" />
          </v-badge>
        </div>
        <div class="topbar-user-meta">
          <div class="topbar-user-name">{{ loginUser?.nickname }}</div>
          <div class="topbar-user-status" title="设置心情" @click.stop="signatureDialogStore.open()">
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
      <TopBarMenu />
    </div>
  </div>
</template>

<script setup lang="ts">
  import Avatar from '@/components/Avatar.vue'
  import SpaceSwitcher from '@/components/SpaceSwitcher.vue'
  import { useLoginUserStore } from '@/stores/loginUserStore'
  import { useSignatureDialogStore } from '@/stores/signatureDialogStore'
  import { useUserCardStore } from '@/stores/userCardStore'
  import colorService from '@/utils/toolUtil'
  import TopBarMenu from '@/views/layout/components/GlobalTopBar/TopBarMenu.vue'
  import TopbarSearch from '@/views/layout/components/GlobalTopBar/TopbarSearch.vue'
  import TopBarNotification from '@/views/layout/components/TopBarNotification.vue'
  import { storeToRefs } from 'pinia'
  import { computed } from 'vue'

  const loginUserStore = useLoginUserStore()
  const { user: loginUser } = storeToRefs(loginUserStore)
  const userCardStore = useUserCardStore()
  const signatureDialogStore = useSignatureDialogStore()

  /** 个人档案：点自己 → 把自己作为名片打开（弹窗实例在 MainLayoutView） */
  const openProfile = () => {
    if (loginUser.value) userCardStore.open(loginUser.value)
  }

  // 右上角头像状态点颜色：与通讯录/会话列表一致（基于用户状态）
  const selfStatusColor = computed(() => {
    if (!loginUser.value) return '#a1a1a1'
    return colorService.getStatusColor(loginUser.value)
  })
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
    z-index: 1000;
    // 不裁剪：让搜索框的下拉联想结果能延伸到顶栏下方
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

  // ---- 右侧 ----
  // 鲜艳模式：中间搜索框 / 左侧会话切换胶囊为浅色底，内部文字需局部翻转回深色（否则整树反白后白字白底）
  html.theme-vivid:not(.theme-dark) .global-topbar .topbar-search,
  html.theme-vivid:not(.theme-dark) .global-topbar .topbar-mode-switch {
    --v-theme-on-surface: 33, 33, 33;
  }

  html.theme-vivid .global-topbar .topbar-user:hover {
    background: rgba(255, 255, 255, 0.12);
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
    cursor: pointer;
    border-radius: 4px;
    transition: background-color 0.15s;
  }

  .topbar-user-status:hover {
    background-color: rgba(var(--v-theme-primary), 0.1);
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
