<template>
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
          title="系统设定"
          value="config"
          :active="activeMenu === 'config'"
          color="primary"
          rounded="lg"
          @click="activeMenu = 'config'"
        />
      </v-list>
    </v-navigation-drawer>

    <v-main class="pd-5" style="overflow-y: auto">
      <user-manage-panel v-if="activeMenu === 'users'" />
      <system-config-panel v-if="activeMenu === 'config'" />
    </v-main>
  </v-layout>
</template>

<script setup lang="ts">
  import { useLoginUserStore } from '@/stores/loginUserStore'
  import { resolveAvatarUrl } from '@/utils/avatarUtil'
  import UserManagePanel from '@/views/system/user/UserManagePanel.vue'
  import SystemConfigPanel from '@/views/system/SystemConfigPanel.vue'
  import { ref } from 'vue'
  // 用户
  const { user } = useLoginUserStore()

  const activeMenu = ref<'users' | 'config'>('users')
</script>

<style scoped>
  .system-layout {
    height: 100vh;
    background: #f6f8fb;
    overflow: hidden;
  }
  .system-drawer {
    border-right: 1px solid #e9edf3;
    background: linear-gradient(180deg, #f8fbff 0%, #2e5085 100%);
  }
  .drawer-brand {
    background: #cbd6e9;
  }
  .system-main {
    padding: 20px;
  }
</style>

<style>
  /* 后台管理全局字体 */
  .system-layout,
  .system-layout * {
    font-family: 'Microsoft YaHei', '微软雅黑', sans-serif !important;
  }
</style>
