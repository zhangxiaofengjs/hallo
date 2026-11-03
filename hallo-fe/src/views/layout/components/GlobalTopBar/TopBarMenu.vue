<template>
  <!-- 顶栏齿轮菜单-->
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
      <button type="button" class="topbar-menu-item" @click="secondaryPanelStore.openFiles()">
        <v-icon icon="mdi-folder-multiple-outline" size="15" class="topbar-menu-icon" />
        <span>文件库</span>
      </button>
      <button type="button" class="topbar-menu-item" @click="themeStore.openDialog()">
        <v-icon icon="mdi-theme-light-dark" size="15" class="topbar-menu-icon" />
        <span>主题</span>
      </button>
      <div v-if="canManageSpace" class="topbar-menu-sep" />
      <button
        v-if="canManageSpace"
        type="button"
        class="topbar-menu-item"
        @click="spaceSettingDialogStore.open()"
      >
        <v-icon icon="mdi-account-cog" size="15" class="topbar-menu-icon" />
        <span>空间设置</span>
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
      <button type="button" class="topbar-menu-item" @click="passwordDialogStore.open()">
        <v-icon icon="mdi-lock-reset" size="15" class="topbar-menu-icon" />
        <span>修改密码</span>
      </button>
      <button type="button" class="topbar-menu-item" @click="handleLogout">
        <v-icon icon="mdi-logout" size="15" class="topbar-menu-icon" />
        <span>退出登录</span>
      </button>
    </div>
  </v-menu>
</template>

<script setup lang="ts">
  import { SpaceRoleEnum } from '@/enums/spaceEnum'
  import { UserRoleEnum } from '@/enums/userEnum'
  import { useLoginUserStore } from '@/stores/loginUserStore'
  import { usePasswordDialogStore } from '@/stores/passwordDialogStore'
  import { useSecondaryPanelStore } from '@/stores/secondaryPanelStore'
  import { useSpaceSettingDialogStore } from '@/stores/spaceSettingDialogStore'
  import { useThemeStore } from '@/stores/themeStore'
  import { storeToRefs } from 'pinia'
  import { computed } from 'vue'
  import { useRouter } from 'vue-router'

  const loginUserStore = useLoginUserStore()
  const { user: loginUser } = storeToRefs(loginUserStore)
  const secondaryPanelStore = useSecondaryPanelStore()
  const themeStore = useThemeStore()
  const passwordDialogStore = usePasswordDialogStore()
  const spaceSettingDialogStore = useSpaceSettingDialogStore()
  const router = useRouter()

  // 当前激活空间的管理权限：只有该空间的管理员/拥有者才看得到「空间设置」
  const currentSpace = computed(() =>
    loginUser.value?.spaces?.find((space) => space.spaceUid === loginUserStore.activeSpaceUid)
  )
  const canManageSpace = computed(
    () => (currentSpace.value?.role ?? SpaceRoleEnum.MEMBER) >= SpaceRoleEnum.ADMIN
  )

  /** 后台管理：新标签页打开，不打断当前会话 */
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
  // 齿轮图标始终显示为主题色，hover 时轻微降低透明度作为反馈
  .topbar-btn {
    flex-shrink: 0;
    color: rgb(var(--v-theme-primary)) !important;

    &:hover {
      opacity: 0.85;
    }
  }

  // 鲜艳模式（关闭混色）：纯主题色底，图标反色保证可见
  html.theme-vivid:not(.theme-dark) .topbar-btn {
    color: rgb(var(--theme-vivid-on-surface)) !important;
  }

  // ---- 菜单（自定义实现：不用 v-list，字号/间距/图标颜色完全可控）----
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

  // 菜单内的分组分隔线
  .topbar-menu-sep {
    height: 1px;
    margin: 4px 0;
    background: rgba(var(--v-theme-on-surface), 0.1);
  }
</style>
