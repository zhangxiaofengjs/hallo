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
            @click="selectMenu('users')"
          />
          <v-list-item
            prepend-icon="mdi-database-outline"
            title="空间管理"
            value="spaces"
            :active="activeMenu === 'spaces'"
            color="primary"
            rounded="lg"
            @click="selectMenu('spaces')"
          />
          <v-list-item
            prepend-icon="mdi-clock-outline"
            title="计划任务管理"
            value="batch"
            :active="activeMenu === 'batch'"
            color="primary"
            rounded="lg"
            @click="selectMenu('batch')"
          />
          <v-list-item
            prepend-icon="mdi-cog-outline"
            title="系统设置"
            value="config"
            :active="activeMenu === 'config'"
            color="primary"
            rounded="lg"
            @click="selectMenu('config')"
          />
        </v-list>
      </v-navigation-drawer>

      <v-main style="overflow-y: auto">
        <user-manage-panel v-if="activeMenu === 'users'" />
        <space-manage-panel v-if="activeMenu === 'spaces'" />
        <batch-job-manage-panel v-if="activeMenu === 'batch'" />
        <system-config-panel v-if="activeMenu === 'config'" />
      </v-main>
    </v-layout>
  </v-theme-provider>
</template>

<script setup lang="ts">
  import { useLoginUserStore } from '@/stores/loginUserStore'
  import { resolveAvatarUrl } from '@/utils/avatarUtil'
  import BatchJobManagePanel from '@/views/system/batch/BatchJobManagePanel.vue'
  import SystemConfigPanel from '@/views/system/SystemConfigPanel.vue'
  import SpaceManagePanel from '@/views/system/space/SpaceManagePanel.vue'
  import UserManagePanel from '@/views/system/user/UserManagePanel.vue'
  import { computed } from 'vue'
  import { useRoute, useRouter } from 'vue-router'

  const { user } = useLoginUserStore()
  const route = useRoute()
  const router = useRouter()

  const TABS = ['users', 'spaces', 'batch', 'config'] as const
  type Tab = (typeof TABS)[number]

  // 当前菜单由 URL query 驱动：刷新/分享 ?tab=xx 可定位；非法值回退 users
  const activeMenu = computed<Tab>(() => {
    const tab = route.query.tab
    return typeof tab === 'string' && (TABS as readonly string[]).includes(tab)
      ? (tab as Tab)
      : 'users'
  })

  const selectMenu = (tab: Tab) => {
    if (tab === activeMenu.value) return
    router.replace({ query: { ...route.query, tab } })
  }
</script>

<style scoped>
  .system-layout {
    height: 100vh;
    background: rgba(var(--v-theme-primary), 0.04);
    overflow: hidden;
    /* 后台管理固定品牌窃蓝 #58A1B5（覆盖全局主题色，含用户自选/黑色主题）：
       抽屉、主色按钮、激活态恒为品牌窃蓝的白天观感，不随用户主题色变化 */
    --v-theme-primary: 88, 161, 181;
    --v-theme-on-primary: 255, 255, 255;
  }
  .system-drawer {
    border-right: 1px solid rgba(var(--v-theme-primary), 0.12);
    /* 淡雅底：与前端左侧栏共用 global.less 的 --panel-tint-bg 配方；
       此处作用域内 --v-theme-primary 被固定为品牌色，故解析出的底色恒为品牌色掺灰 */
    background-color: rgba(var(--v-theme-primary), 0.3);
    background: var(--panel-tint-bg);
  }
  .drawer-brand {
    background: transparent;
  }

  /* 高亮菜单文字改为黑色，避免 primary 蓝在淡色底上对比度不足 */
  .system-drawer :deep(.v-list-item--active) {
    color: #000 !important;
  }
  .system-drawer :deep(.v-list-item--active .v-list-item-title),
  .system-drawer :deep(.v-list-item--active .v-icon) {
    color: #000 !important;
  }
</style>
