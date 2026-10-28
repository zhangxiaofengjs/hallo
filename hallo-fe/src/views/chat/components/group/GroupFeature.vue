<template>
  <!-- 群在线人数胶囊 -->
  <Teleport v-if="isGroup && countTarget" :to="countTarget">
    <span
      class="chat-header-count"
      :title="`在线：${userOnlineCount}人 / 总人数：${userTotalCount}人`"
    >
      {{ userOnlineCount }} / {{ userTotalCount }}
    </span>
  </Teleport>
  <!-- 群头部操作按钮 -->
  <Teleport v-if="isGroup && actionsTarget" :to="actionsTarget">
    <v-btn icon="mdi-cog" color="primary" variant="text" title="群管理" @click="openManage()" />
    <v-btn
      icon="mdi-bullhorn"
      color="primary"
      variant="text"
      title="群公告"
      @click="openAnnouncements()"
    />
    <!-- 更多操作（⋮） -->
    <v-menu v-model="historyMenuOpen" location="bottom end" :close-on-content-click="true">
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
        <button type="button" class="topbar-menu-item" @click="openCheckinHistory">
          <v-icon icon="mdi-clipboard-text-clock-outline" size="15" class="topbar-menu-icon" />
          <span>群签到记录</span>
        </button>
      </div>
    </v-menu>
  </Teleport>
  <!-- 群公告 -->
  <AnnouncementCenter ref="announcementCenterRef" :group-uid="groupUid" />
  <!-- 群管理 -->
  <GroupManageCenter
    ref="manageCenterRef"
    :group-uid="groupUid || ''"
    :group-name="groupName"
    :group-avatar="groupAvatar"
    :users="groupUsers"
    :login-user-uid="loginUserUid"
    @refresh="loadUserStatus"
    @self-removed="handleSelfRemoved"
    @group-updated="handleGroupInfoUpdated"
  />
</template>

<script lang="ts" setup>
  import { useToast } from '@/composables/useToast'
  import { UserEventTypeEnum } from '@/enums/eventTypeEnum'
  import { UserEnum } from '@/enums/userEnum'
  import { useLoginUserStore } from '@/stores/loginUserStore'
  import { useWebSocketStore } from '@/stores/websocketStore'
  import type { User } from '@/types/user'
  import AnnouncementCenter from '@/views/chat/components/group/GroupFeature/AnnouncementCenter.vue'
  import GroupManageCenter from '@/views/chat/components/group/GroupFeature/GroupManageCenter.vue'
  import { useUsers } from '@/views/chat/composables/group/useUsers'
  import { storeToRefs } from 'pinia'
  import { computed, onMounted, onUnmounted, ref } from 'vue'
  import { useRouter } from 'vue-router'

  /** 群功能宿主：自持群成员数据与群事件，驱动公告/群管理子组件 */
  const props = defineProps<{
    user: User | undefined
    /** 头部名字右侧在线人数胶囊占位容器（Teleport 目标） */
    countTarget: HTMLElement | null
    /** 群操作按钮占位容器（Teleport 目标） */
    actionsTarget: HTMLElement | null
  }>()

  const emit = defineEmits<{
    /** 公告编辑 → 父级置灰旧卡片 */
    'announcement-updated': [oldMessageId: number]
    /** 公告删除 → 父级置灰对应卡片 */
    'announcement-deleted': [announcementId: number]
    /** 「群签到记录」菜单 → 打开签到记录 */
    'checkin-history': []
  }>()

  const toast = useToast()
  const router = useRouter()
  const websocketStore = useWebSocketStore()
  const loginUserStore = useLoginUserStore()
  const { user: loginUser } = storeToRefs(loginUserStore)

  const isGroup = computed(() => props.user?.type === UserEnum.GROUP)
  const groupUid = computed(() => (isGroup.value ? props.user?.uid : undefined))
  const groupName = computed(() => props.user?.nickname ?? '')
  const groupAvatar = computed(() => props.user?.avatar)
  const loginUserUid = computed(() => loginUser.value?.uid ?? '')

  // ========== 群成员数据层 ==========
  const usersApi = useUsers({
    groupUid: () => groupUid.value,
    showError: toast.errorFn('群成员操作失败'),
  })
  const {
    groupUsers,
    userOnlineCount,
    userTotalCount,
    loadUserStatus,
    handleStatusEvent,
    memberNameMap,
    memberRoleMap,
  } = usersApi

  const announcementCenterRef = ref<InstanceType<typeof AnnouncementCenter>>()
  const manageCenterRef = ref<InstanceType<typeof GroupManageCenter>>()
  const historyMenuOpen = ref(false)

  // ========== 群领域事件（WebSocket 自订阅） ==========
  /** 处理群 WebSocket 事件（上下线/公告/群信息/成员变更） */
  const handleGroupEvent = (event: any) => {
    // 上下线：更新在线统计（事件无 groupUid，是否本群成员由 handleStatusEvent 校验）
    if (
      event.eventType === UserEventTypeEnum.USER_ONLINE ||
      event.eventType === UserEventTypeEnum.USER_OFFLINE
    ) {
      handleStatusEvent(event.userUid!, event.eventType === UserEventTypeEnum.USER_ONLINE)
      return
    }
    // 仅处理当前群的事件
    if (event.groupUid !== groupUid.value) return
    // 公告事件交给 AnnouncementCenter
    announcementCenterRef.value?.handleEvent(event)
    // 公告编辑 → 通知父级置灰旧卡片
    if (event.eventType === UserEventTypeEnum.ANNOUNCEMENT_UPDATED && event.oldMessageId) {
      emit('announcement-updated', event.oldMessageId)
    }
    // 公告删除 → 通知父级置灰对应卡片
    if (event.eventType === UserEventTypeEnum.ANNOUNCEMENT_DELETED) {
      emit('announcement-deleted', event.announcementId)
    }
    // 群信息变更 → 同步头部/会话列表/群管理
    if (event.eventType === UserEventTypeEnum.GROUP_UPDATED) {
      handleGroupInfoUpdated({ name: event.name, avatar: event.avatar })
    }
    // 群成员/角色变更 → 刷新成员数据
    if (
      event.eventType === UserEventTypeEnum.GROUP_USER_CHANGED ||
      event.eventType === UserEventTypeEnum.GROUP_ROLE_CHANGED
    ) {
      loadUserStatus()
    }
  }

  // 被移出群组/群组被删除 → 刷新联系人并回到首页
  const handleSelfRemoved = () => {
    window.dispatchEvent(new CustomEvent('refresh-contacts'))
    router.push('/')
  }

  // 群信息变更 → 派发事件同步头部/会话列表/群管理
  const handleGroupInfoUpdated = (info: { name: string; avatar?: string }) => {
    window.dispatchEvent(new CustomEvent('refresh-contacts'))
    window.dispatchEvent(
      new CustomEvent('group-info-updated', {
        detail: { uid: groupUid.value, name: info.name, avatar: info.avatar ?? null },
      })
    )
  }

  /** 会话加载入口：并行加载群成员与未读公告 */
  async function loadGroupSession() {
    await Promise.all([loadUserStatus(), announcementCenterRef.value?.loadUnread()])
  }

  // 自订阅群事件（仅挂载期间生效）
  let unsubscribe: (() => void) | null = null
  onMounted(() => {
    unsubscribe = websocketStore.subscribe((type, data) => {
      if (type !== 'event') return
      handleGroupEvent(data)
    })
  })
  onUnmounted(() => {
    if (unsubscribe) {
      unsubscribe()
      unsubscribe = null
    }
  })

  // ========== 群功能入口 ==========
  /** 打开群管理对话框 */
  function openManage() {
    manageCenterRef.value?.open()
  }
  /** 打开群公告列表 */
  function openAnnouncements() {
    announcementCenterRef.value?.openList()
  }
  /** 「群签到记录」菜单→ 通知父级打开历史弹窗 */
  function openCheckinHistory() {
    historyMenuOpen.value = false
    emit('checkin-history')
  }

  // 暴露给父级驱动（openManage/openAnnouncements 仅被内部 Teleport 按钮调用，不外露）
  defineExpose({
    view: (id: number) => announcementCenterRef.value?.view(id),
    loadGroupSession,
    groupUsers,
    memberNameMap,
    memberRoleMap,
    userOnlineCount,
    userTotalCount,
  })
</script>

<style scoped>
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
