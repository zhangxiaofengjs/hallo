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
      <TopBarUser />

      <div class="topbar-sep"></div>

      <!-- 齿轮菜单 -->
      <TopBarMenu />
    </div>
  </div>
</template>

<script setup lang="ts">
  import SpaceSwitcher from '@/components/SpaceSwitcher.vue'
  import TopBarMenu from '@/views/layout/components/GlobalTopBar/TopBarMenu.vue'
  import TopbarSearch from '@/views/layout/components/GlobalTopBar/TopbarSearch.vue'
  import TopBarUser from '@/views/layout/components/GlobalTopBar/TopBarUser.vue'
  import TopBarNotification from '@/views/layout/components/TopBarNotification.vue'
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

  .topbar-sep {
    width: 1px;
    height: 22px;
    background: rgba(var(--v-theme-on-surface), 0.12);
    margin: 0 4px;
    flex-shrink: 0;
  }

  // ===== 黑天模式：顶栏近黑底 + 细浅边框（Vuetify 切 dark 时 <v-app> 根带 .v-theme--dark） =====
  .v-theme--dark .global-topbar {
    background: rgb(var(--v-theme-background));
    border-bottom: 1px solid rgba(255, 255, 255, 0.08);
  }
</style>
