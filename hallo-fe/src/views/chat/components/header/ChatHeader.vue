<template>
  <v-card-title class="chat-header-bar pa-2 d-flex align-center flex-grow-0 flex-shrink-0">
    <v-icon
      v-if="mode === 'main'"
      :icon="user?.type === UserEnum.GROUP ? 'mdi-account-group' : 'mdi-account'"
      color="primary"
      size="22"
      class="mr-2"
    />
    <div class="flex-grow-1 d-flex align-baseline gap-2 chat-header-title-wrap">
      <div class="chat-header-name">{{ displayTitle }}</div>
      <!-- 群在线人数：仅主会话群聊 -->
      <div
        v-if="mode === 'main'"
        class="text-caption text-medium-emphasis text-left chat-header-status"
      >
        <span
          v-if="user?.type === UserEnum.GROUP"
          class="chat-header-count"
          :title="`在线：${onlineCount}人 / 总人数：${totalCount}人`"
        >
          {{ onlineCount }} / {{ totalCount }}
        </span>
      </div>
    </div>
    <!-- 头部动作：特性提供的组件 + ⋮ 菜单 -->
    <div class="d-flex chat-header-actions">
      <component :is="action.component" v-for="action in headerActions" :key="action.id" />
      <v-menu
        v-if="menuActions.length"
        v-model="headerMenuOpen"
        location="bottom end"
        :close-on-content-click="true"
      >
        <template #activator="{ props: menuProps }">
          <v-btn
            v-bind="menuProps"
            icon="mdi-dots-vertical"
            color="primary"
            variant="text"
            title="更多"
          />
        </template>
        <div class="topbar-menu">
          <button
            v-for="action in menuActions"
            :key="action.id"
            type="button"
            class="topbar-menu-item"
            @click="runAction(action)"
          >
            <v-icon :icon="action.icon" size="15" class="topbar-menu-icon" />
            <span>{{ action.title }}</span>
          </button>
        </div>
      </v-menu>
    </div>
  </v-card-title>
  <v-divider></v-divider>
</template>

<script lang="ts" setup>
  import { UserEnum, UserStatusEnum } from '@/enums/userEnum'
  import type { User } from '@/types/user'
  import type { HeaderActionItem, MenuActionItem } from '@/views/chat/features/types'
  import { useThreadContext } from '@/views/chat/composables/session/sessionContext'
  import type { SessionMode } from '@/views/chat/types/session'
  import { computed, ref } from 'vue'

  /**
   * 会话头部：主会话与消息列共用，title 为已格式化的展示名；
   * 主会话额外显示会话图标与群在线人数，右侧动作由会话区特性注册表提供。
   */
  const props = withDefaults(
    defineProps<{
      /** main：主聊天面板；thread：消息列面板 */
      mode?: SessionMode
      /** main：当前会话对象（图标与群人数用） */
      user?: User
      /** 展示名：未指定时回退主会话昵称（消息列传已格式化标题） */
      title?: string
      /** 群成员列表（用于展示在线 / 总人数） */
      members?: User[]
      /** 会话区特性提供的头部/菜单动作（run 已绑定上下文） */
      actions?: (HeaderActionItem | MenuActionItem)[]
    }>(),
    {
      mode: 'main',
      user: undefined,
      title: '',
      members: () => [],
      actions: () => [],
    }
  )

  /** 消息列模式下标题由 thread 上下文提供（会话名截断 + 消息列 id 兜底）；主会话回退会话名 */
  const threadCtx = useThreadContext()
  const displayTitle = computed(() => props.title || threadCtx?.title.value || props.user?.nickname)

  const onlineCount = computed(
    () => props.members.filter((m) => m.status === UserStatusEnum.ONLINE).length
  )
  const totalCount = computed(() => props.members.length)
  const headerMenuOpen = ref(false)
  const headerActions = computed<HeaderActionItem[]>(() =>
    props.actions.filter((action): action is HeaderActionItem => action.placement === 'header')
  )
  const menuActions = computed<MenuActionItem[]>(() =>
    props.actions.filter((action): action is MenuActionItem => action.placement === 'menu')
  )

  const runAction = (action: MenuActionItem) => {
    headerMenuOpen.value = false
    action.run()
  }
</script>

<style scoped>
  /* ===== 聊天头部（单行紧凑布局）===== */
  .chat-header-bar {
    height: 50px;
  }

  .chat-header-title-wrap {
    min-width: 0;
  }

  .chat-header-name {
    font-size: 18px;
    font-weight: 600;
    line-height: 1.5;
    min-width: 0;
    white-space: nowrap;
    overflow: hidden;
    text-overflow: ellipsis;
  }

  .chat-header-status {
    flex-shrink: 0;
    line-height: 1.2;
    white-space: nowrap;
    align-self: center;
  }

  /* 「在线 X / 总人数 Y」胶囊 */
  .chat-header-count {
    display: inline-flex;
    align-items: center;
    height: 22px;
    margin-left: 4px;
    padding: 0 10px;
    border-radius: 999px;
    background: rgba(var(--v-theme-primary), 0.12);
    color: rgb(var(--v-theme-primary));
    font-size: 12px;
    font-weight: 500;
    line-height: 1;
    white-space: nowrap;
  }
</style>
