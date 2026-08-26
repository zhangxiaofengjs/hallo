<template>
  <!-- 后台管理固定白天主题，不随全局明暗变化。
       with-background：让主题提供层自身铺白色背景，否则 .system-layout 的半透明浅底
       会透出 <v-app> 的黑天底色，导致后台页背景仍偏黑 -->
  <v-theme-provider theme="light" with-background>
    <v-layout class="system-layout">
      <v-navigation-drawer permanent width="240" class="system-drawer">
        <div class="drawer-brand px-4 py-3">
          <div class="text-subtitle-1 font-weight-bold">Hallo Admin</div>
          <div class="text-caption text-medium-emphasis">后台管理</div>
        </div>

        <v-divider />

        <v-list class="py-2">
          <v-list-item
            :prepend-avatar="resolveAvatarUrl(user?.avatar)"
            :title="user?.nickname"
            :subtitle="user?.mail"
          />
        </v-list>

        <v-divider />

        <v-list nav density="comfortable" class="py-2">
          <v-list-item
            prepend-icon="mdi-account-group"
            title="用户管理"
            value="users"
            :active="activeMenu === 'users'"
            color="primary"
            rounded="lg"
            @click="activeMenu = 'users'"
          />
          <v-list-item
            prepend-icon="mdi-cog-outline"
            title="系统设置"
            value="config"
            :active="activeMenu === 'config'"
            color="primary"
            rounded="lg"
            @click="activeMenu = 'config'"
          />
        </v-list>
      </v-navigation-drawer>

      <v-main style="overflow-y: auto">
        <user-manage-panel v-if="activeMenu === 'users'" />
        <system-config-panel v-if="activeMenu === 'config'" />
      </v-main>
    </v-layout>
  </v-theme-provider>
</template>

<script setup lang="ts">
  import { useLoginUserStore } from '@/stores/loginUserStore'
  import { resolveAvatarUrl } from '@/utils/avatarUtil'
  import SystemConfigPanel from '@/views/system/SystemConfigPanel.vue'
  import UserManagePanel from '@/views/system/user/UserManagePanel.vue'
  import { ref } from 'vue'

  const { user } = useLoginUserStore()

  const activeMenu = ref<'users' | 'config'>('users')
</script>

<style scoped>
  .system-layout {
    height: 100vh;
    background: rgba(var(--v-theme-primary), 0.04);
    overflow: hidden;
    /* 后台管理固定使用默认蓝作为 primary（覆盖全局主题色，含黑色 #000000），
       保证抽屉渐变/主色按钮/激活态始终是白天观感，不随用户所选主题色变化 */
    --v-theme-primary: 97, 153, 221;
    --v-theme-on-primary: 255, 255, 255;
  }
  .system-drawer {
    border-right: 1px solid rgba(var(--v-theme-primary), 0.12);
    /* 与前端左侧栏一致：去渐变，纯色底 + 掺 60% 灰 */
    background: color-mix(
      in srgb,
      rgba(var(--v-theme-primary), 0.5) 40%,
      rgba(128, 128, 128, 0.5) 60%
    );
  }
  .drawer-brand {
    background: transparent;
  }
</style>

<style>
  /* 后台管理全局字体 */
  .system-layout,
  .system-layout * {
    font-family: 'Microsoft YaHei', '微软雅黑', sans-serif !important;
  }
</style>
