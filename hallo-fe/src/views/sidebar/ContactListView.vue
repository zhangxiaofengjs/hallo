<template>
  <div class="h-100 d-flex flex-column">
    <div class="side-list">
      <template v-for="userGroup in filteredUserGroups" :key="userGroup.type">
        <!-- 分组标题：收藏 / 群组 / 好友 -->
        <div class="side-subheader" @click="toggleGroupCollapse(userGroup.type)">
          <v-icon
            :icon="collapsedGroups[userGroup.type] ? 'mdi-chevron-right' : 'mdi-chevron-down'"
            size="18"
            class="side-subheader__chevron"
          />
          <v-icon :icon="getGroupIcon(userGroup.type)" size="18" class="side-subheader__icon" />
          <span class="side-subheader__title">{{ USER_GROUP_TYPE_MAP[userGroup.type] }}</span>
          <div class="side-subheader__actions">
            <v-icon
              v-if="userGroup.type === 'group'"
              class="icon-hover-primary"
              title="添加群组"
              @click.stop="showAddGroupDialog = true"
            >
              mdi-account-multiple-plus
            </v-icon>
            <v-icon
              v-if="userGroup.type === 'friend'"
              class="icon-hover-primary"
              title="添加好友"
              @click.stop="showContactOverviewDialog = true"
            >
              mdi-account-plus
            </v-icon>
          </div>
        </div>

        <template v-if="!collapsedGroups[userGroup.type]">
          <v-list-item
            v-for="user in userGroup.users"
            :key="user.uid"
            density="comfortable"
            :lines="false"
            @click="handleContactClick(user)"
            :value="user"
            color="primary"
            :class="{ 'unread-item': user.unread, 'active-item': user.uid === activeChatUid }"
          >
            <template v-slot:prepend>
              <div class="d-flex align-center">
                <!-- 状态指示器 -->
                <v-badge
                  dot
                  :color="colorService.getStatusColor(user)"
                  location="bottom right"
                  offset-x="6"
                  offset-y="0"
                >
                  <v-avatar
                    size="32"
                    :color="colorService.getAvatarColor(user.uid)"
                    :text="user.nickname?.substring(0, 1)"
                    :image="resolveAvatarUrl(user.avatar)"
                    class="mr-2"
                  ></v-avatar>
                </v-badge>
              </div>
            </template>
            <v-list-item-title class="text-truncate" style="font-size: 14px">
              {{ user.nickname }}
              <!-- 未读@我的红字提醒（仅群聊） -->
              <span
                v-if="userGroup.type === 'group' && (user.mentionUnread ?? 0) > 0"
                class="mention-reminder"
              >
                [@你]
              </span>
              <!-- 未读[新公告]的红字提醒（仅群聊） -->
              <transition name="badge-pop">
                <span
                  v-if="userGroup.type === 'group' && (user.announcementUnread ?? 0) > 0"
                  class="announcement-reminder"
                >
                  [新公告]
                </span>
              </transition>
              <!-- 表情状态：tooltip 显示签名 -->
              <v-tooltip
                v-if="user.personalStatus"
                :text="user.personalSignature || ''"
                :disabled="!user.personalSignature"
                location="bottom"
              >
                <template v-slot:activator="{ props }">
                  <span v-bind="props" class="contact-emoji-status">{{ user.personalStatus }}</span>
                </template>
              </v-tooltip>
              <!-- 仅文字、无表情：显示默认图标 -->
              <v-tooltip
                v-else-if="user.personalSignature"
                :text="user.personalSignature"
                location="bottom"
              >
                <template v-slot:activator="{ props }">
                  <v-icon
                    v-bind="props"
                    icon="mdi-chat-processing"
                    size="22px"
                    class="contact-text-icon text-medium-emphasis"
                  />
                </template>
              </v-tooltip>
            </v-list-item-title>
            <template v-slot:append>
              <transition name="badge-pop">
                <span v-if="user.unread" class="unread-badge">
                  {{ user.unread > 99 ? '99+' : user.unread }}
                </span>
              </transition>
              <v-menu
                v-if="userGroup.type === 'friend'"
                location="end"
                :close-on-content-click="true"
                offset="4"
              >
                <template v-slot:activator="{ props: menuProps }">
                  <v-btn
                    v-bind="menuProps"
                    icon="mdi-dots-horizontal"
                    variant="text"
                    size="small"
                    density="comfortable"
                    class="contact-menu-trigger"
                    @click.stop
                  />
                </template>
                <v-list density="compact" class="py-1" min-width="90">
                  <div
                    class="contact-menu-delete-item d-flex align-center px-2 py-2"
                    @click="handleDeleteContact(user)"
                  >
                    <v-icon icon="mdi-account-remove" size="16" color="error" class="mr-1" />
                    <span style="font-size: 13px; color: rgb(var(--v-theme-error))">删除</span>
                  </div>
                </v-list>
              </v-menu>
            </template>
          </v-list-item>
        </template>
      </template>

      <!-- 搜索无结果占位 -->
      <div v-if="searchKeyword && !filteredUserGroups.length" class="side-empty">无匹配联系人</div>
    </div>

    <contact-overview-dialog
      v-model="showContactOverviewDialog"
      mode="addFriend"
      @confirm="handleAddFriends"
    ></contact-overview-dialog>

    <v-dialog v-model="showAddGroupDialog" max-width="400" persistent>
      <v-card :ref="setDialogCardRef">
        <v-card-title :ref="setTitleRef" style="cursor: move; user-select: none">
          添加群组
        </v-card-title>
        <v-divider></v-divider>
        <v-card-text>
          <v-text-field
            v-model="newGroupName"
            placeholder="请输入群组名称"
            variant="outlined"
            hide-details
            density="compact"
            @keyup.enter="handleAddGroup"
          ></v-text-field>
        </v-card-text>
        <v-divider></v-divider>
        <v-card-actions>
          <v-spacer></v-spacer>
          <v-btn color="grey" variant="flat" size="small" @click="showAddGroupDialog = false">
            取消
          </v-btn>
          <v-btn color="primary" variant="flat" size="small" @click="handleAddGroup">确定</v-btn>
        </v-card-actions>
      </v-card>
    </v-dialog>
  </div>
</template>

<script lang="ts" setup>
  import ContactOverviewDialog from '@/components/ContactOverviewDialog.vue'
  import { useShowYesNoDialog } from '@/composables/useComDialog'
  import { useContactSearch } from '@/composables/useContactSearch'
  import { useDialogController } from '@/composables/useDialogController'
  import { useToast } from '@/composables/useToast'
  import { USER_GROUP_TYPE_MAP } from '@/constants/userConstant'
  import { EventTypeEnum } from '@/enums/eventTypeEnum'
  import { MessageStatus } from '@/enums/messageEnum'
  import { UserEnum, UserGroupEnum, UserStatusEnum } from '@/enums/userEnum'
  import groupService from '@/services/groupService'
  import userService from '@/services/userService'
  import { useLoginUserStore } from '@/stores/loginUserStore'
  import { useWebSocketStore } from '@/stores/websocketStore'
  import type { Message } from '@/types/message'
  import type { User, UserGroup } from '@/types/user'
  import { resolveAvatarUrl } from '@/utils/avatarUtil'
  import { isMentioningMe } from '@/utils/mentionUtil'
  import colorService from '@/utils/toolUtil'
  import '@styles/common.less'
  import { storeToRefs } from 'pinia'
  import { computed, onMounted, onUnmounted, ref, watch } from 'vue'
  import { useRoute, useRouter } from 'vue-router'

  const router = useRouter()
  const route = useRoute()
  const loginUserStore = useLoginUserStore()
  const { user: loginUser } = storeToRefs(loginUserStore)
  const websocketStore = useWebSocketStore()

  // 当前正在聊天的联系人
  const activeChatUid = computed(() => route.params.uid as string | undefined)
  const showAddGroupDialog = ref(false)
  const showContactOverviewDialog = ref(false)
  const newGroupName = ref('')

  // 可拖拽对话框（添加群组）
  const dialogCardRef = ref<HTMLElement | null>(null)
  const titleRef = ref<HTMLElement | null>(null)
  function setDialogCardRef(el: any) {
    dialogCardRef.value = el instanceof HTMLElement ? el : el?.$el || null
  }
  function setTitleRef(el: any) {
    titleRef.value = el instanceof HTMLElement ? el : el?.$el || null
  }
  const userGroups = ref<UserGroup[]>([])
  const toast = useToast()
  const collapsedGroups = ref<Record<string, boolean>>({})

  const toggleGroupCollapse = (type: string) => {
    collapsedGroups.value[type] = !collapsedGroups.value[type]
  }

  // 顶栏搜索关键词（与 MainLayoutView 共享）
  const { keyword: searchKeyword } = useContactSearch()

  /** 搜索过滤：按昵称 / 账号 / 邮箱模糊匹配，无关键词时原样返回 */
  const filteredUserGroups = computed(() => {
    const filter = searchKeyword.value.trim().toLowerCase()
    if (!filter) return userGroups.value
    return userGroups.value
      .map((group) => ({
        ...group,
        users: group.users.filter(
          (u) =>
            u.nickname?.toLowerCase().includes(filter) ||
            u.account?.toLowerCase().includes(filter) ||
            u.mail?.toLowerCase().includes(filter)
        ),
      }))
      .filter((g) => g.users.length > 0)
  })

  const loadContacts = async () => {
    try {
      userGroups.value = await userService.getLoginUserGroups()
      // 同步有效会话 uid 到 store（用于导航守卫）
      const uids = userGroups.value.flatMap((g) => g.users.map((u) => u.uid))
      loginUserStore.setSessionUids(uids)
      // 刷新后守卫因 sessionUids=null 放行的场景：当前活跃聊天已失效则跳回首页
      if (activeChatUid.value && !loginUserStore.sessionUids?.has(activeChatUid.value)) {
        router.push({ path: '/', replace: true })
      }
    } catch (error: any) {
      toast.error(error.message || '加载联系人失败')
    }
  }

  // 接收到 WebSocket 事件时更新联系人列表（好友增删、上下线等）
  const handleEventMessage = (message: any) => {
    if (
      message.eventType === EventTypeEnum.FRIEND_REMOVED ||
      message.eventType === EventTypeEnum.FRIEND_ADDED
    ) {
      loadContacts()
      // 如果正在与被删联系人聊天，关闭右侧聊天界面
      if (
        message.eventType === EventTypeEnum.FRIEND_REMOVED &&
        activeChatUid.value === message.friendUid
      ) {
        router.push('/')
      }
    }
    // 好友在线状态变更
    if (
      message.eventType === EventTypeEnum.USER_ONLINE ||
      message.eventType === EventTypeEnum.USER_OFFLINE
    ) {
      const status =
        message.eventType === EventTypeEnum.USER_ONLINE
          ? UserStatusEnum.ONLINE
          : UserStatusEnum.OFFLINE
      for (const group of userGroups.value) {
        const contact = group.users.find((u) => u.uid === message.userUid)
        if (contact) {
          contact.status = status
          break
        }
      }
    }
    // 群信息变更（名称/头像）
    if (message.eventType === EventTypeEnum.GROUP_UPDATED) {
      for (const group of userGroups.value) {
        if (group.type === UserGroupEnum.GROUP) {
          const g = group.users.find((u) => u.uid === message.groupUid)
          if (g) {
            g.nickname = message.name
            g.avatar = message.avatar ?? undefined
            break
          }
        }
      }
    }
    // 群公告创建/编辑/删除
    if (
      message.eventType === EventTypeEnum.ANNOUNCEMENT_CREATED ||
      message.eventType === EventTypeEnum.ANNOUNCEMENT_UPDATED ||
      message.eventType === EventTypeEnum.ANNOUNCEMENT_DELETED
    ) {
      for (const group of userGroups.value) {
        if (group.type === UserGroupEnum.GROUP) {
          const g = group.users.find((u) => u.uid === message.groupUid)
          if (g) {
            if (g.uid === activeChatUid.value) {
              g.unread = 0
              g.announcementUnread = 0
            } else {
              g.unread = message.unread
              g.announcementUnread = message.announcementUnread
            }
            break
          }
        }
      }
    }
  }

  // 接收到消息时更新未读数和排序
  const handleIncomingMessage = (message: Message) => {
    // 撤回消息不影响未读数
    if (message.status === MessageStatus.RECALLED) return
    // 消息列回复（非广播）不进入主会话流：不动未读数/最后消息时间/置顶排序
    // （回复数 +1 由消息气泡维护，红点由副面板 Tab 维护）
    if (message.threadId != null && !message.broadcast) return

    const isSelfSent = message.from.uid === loginUser.value?.uid

    // 单聊
    if (message.to.type === UserEnum.USER) {
      const contactUid = isSelfSent ? message.to.uid : message.from.uid
      const isActiveChat = contactUid === activeChatUid.value

      for (const group of userGroups.value) {
        if (group.type === UserGroupEnum.FRIEND) {
          const contact = group.users.find((u) => u.uid === contactUid)
          if (contact) {
            if (!isSelfSent && !isActiveChat) {
              contact.unread = (contact.unread || 0) + 1
            }
            contact.lastMessageTime = message.timestamp
            group.users.sort((a, b) => (b.lastMessageTime || 0) - (a.lastMessageTime || 0))
            break
          }
        }
      }
    }
    // 群聊
    else if (message.to.type === UserEnum.GROUP) {
      const isActiveChat = message.to.uid === activeChatUid.value

      for (const group of userGroups.value) {
        if (group.type === UserGroupEnum.GROUP) {
          const g = group.users.find((u) => u.uid === message.to.uid)
          if (g) {
            if (!isSelfSent && !isActiveChat) {
              const isAnnouncement = message.content?.some((s) => s.type === 'announcement')
              if (!isAnnouncement) {
                g.unread = (g.unread || 0) + 1
              }
              if (isMentioningMe(message.content, loginUser.value?.uid)) {
                g.mentionUnread = (g.mentionUnread || 0) + 1
              }
            }
            g.lastMessageTime = message.timestamp
            group.users.sort((a, b) => (b.lastMessageTime || 0) - (a.lastMessageTime || 0))
            break
          }
        }
      }
    }
  }

  let unsubscribeWs: (() => void) | null = null

  onMounted(() => {
    loadContacts()
    window.addEventListener('refresh-contacts', loadContacts)
    unsubscribeWs = websocketStore.subscribe((type, data) => {
      if (type === 'message') handleIncomingMessage(data)
      if (type === 'event') handleEventMessage(data)
    })
  })

  onUnmounted(() => {
    window.removeEventListener('refresh-contacts', loadContacts)
    if (unsubscribeWs) {
      unsubscribeWs()
      unsubscribeWs = null
    }
  })

  // 进入聊天时清除该联系人或群组的未读数
  watch(
    () => route.params.uid,
    (uid) => {
      if (uid) {
        for (const group of userGroups.value) {
          // 单聊
          if (group.type === UserGroupEnum.FRIEND) {
            const contact = group.users.find((u) => u.uid === uid)
            if (contact) {
              contact.unread = 0
              break
            }
          }
          // 群聊
          else if (group.type === UserGroupEnum.GROUP) {
            const g = group.users.find((u) => u.uid === uid)
            if (g) {
              g.unread = 0
              g.mentionUnread = 0
              g.announcementUnread = 0
              break
            }
          }
        }
      }
    }
  )

  // 添加群组关闭时清空输入
  watch(showAddGroupDialog, (val) => {
    if (!val) {
      newGroupName.value = ''
    }
  })

  /**
   * 选择联系人时的动作
   * @param user
   */
  const handleContactClick = (user: User) => {
    // 将用户对象存入 store， 优先使用，避免多余的 getUser API 调用
    loginUserStore.setCurrentChatUser(user)
    //跳转到聊天页面
    router.push({
      path: `/chat/${user.type}/${user.uid}`,
    })
  }

  /**
   * 添加群组
   */
  const handleAddGroup = async () => {
    const name = newGroupName.value.trim()
    try {
      await groupService.addGroup(name)
      userGroups.value = await userService.getLoginUserGroups()
      window.dispatchEvent(new CustomEvent('refresh-contacts'))
      showAddGroupDialog.value = false
    } catch (error: any) {
      toast.error(error.message || '添加群组失败')
    }
  }

  const handleAddFriends = async (users: User[]) => {
    try {
      const uids = users.map((u) => u.uid)
      await userService.addFriends(uids)
      userGroups.value = await userService.getLoginUserGroups()
      window.dispatchEvent(new CustomEvent('refresh-contacts'))
    } catch (error: any) {
      toast.error(error.message || '添加好友失败')
    }
  }

  const dialog = useShowYesNoDialog()

  const handleDeleteContact = (user: User) => {
    dialog.useShowYesNoDialog({
      title: '删除联系人',
      message: `确定要删除联系人"${user.nickname}"吗？（聊天记录仍会保留。）`,
      onConfirm: async () => {
        try {
          await userService.removeFriend(user.uid)
          userGroups.value = await userService.getLoginUserGroups()
          window.dispatchEvent(new CustomEvent('refresh-contacts'))
          // 如果正在与该联系人聊天，关闭右侧聊天界面
          if (activeChatUid.value === user.uid) {
            router.push('/')
          }
          toast.success('联系人已删除')
        } catch (error: any) {
          toast.error(error.message || '删除联系人失败')
        }
      },
    })
  }

  const getGroupIcon = (type: string) => {
    switch (type) {
      case 'favorite':
        return 'mdi-star'
      case 'group':
        return 'mdi-account-group'
      case 'friend':
        return 'mdi-account'
      default:
        return 'mdi-folder'
    }
  }

  useDialogController({
    dialogRef: dialogCardRef,
    dragHandleRef: titleRef,
    onClose: () => {
      showAddGroupDialog.value = false
    },
    onConfirm: handleAddGroup,
  })
</script>

<style lang="less" scoped>
  @import '@styles/variables.less';

  .contact-emoji-status {
    font-size: 14px;
    line-height: 1.25;
    cursor: default;
    flex-shrink: 0;
    margin-left: 4px;
    vertical-align: baseline;
  }

  .contact-text-icon {
    margin-left: 4px;
    vertical-align: baseline;
  }

  .mention-reminder {
    margin-left: 4px;
    font-size: 12px;
    color: #f3543e;
    flex-shrink: 0;
  }

  .unread-item {
    position: relative;
  }

  .announcement-reminder {
    margin-left: 4px;
    font-size: 12px;
    color: #f3543e;
    flex-shrink: 0;
  }

  .unread-item::before {
    content: '';
    position: absolute;
    left: 0;
    top: 8px;
    bottom: 8px;
    width: 3px;
    background: #f3543e;
    border-radius: 0 2px 2px 0;
  }

  .unread-badge {
    display: inline-flex;
    align-items: center;
    justify-content: center;
    min-width: 26px;
    height: 20px;
    padding: 0 7px;
    background: #f3543e;
    color: #fff;
    font-size: 11px;
    font-weight: 700;
    border-radius: 10px;
    line-height: 1;
    letter-spacing: 0.3px;
  }

  // 当前会话高亮
  .active-item {
    background-color: rgba(var(--v-theme-primary), 0.12) !important;

    &:hover {
      background-color: rgba(var(--v-theme-primary), 0.16) !important;
    }

    &::before {
      content: '';
      position: absolute;
      left: 0;
      top: 10px;
      bottom: 10px;
      width: 3px;
      border-radius: 0 3px 3px 0;
      background: rgb(var(--v-theme-primary));
    }
  }

  .badge-pop-enter-active {
    animation: pop-in 0.35s cubic-bezier(0.34, 1.56, 0.64, 1);
  }

  .badge-pop-leave-active {
    animation: pop-out 0.2s ease-in;
  }

  @keyframes pop-in {
    0% {
      transform: scale(0);
      opacity: 0;
    }
    100% {
      transform: scale(1);
      opacity: 1;
    }
  }

  @keyframes pop-out {
    0% {
      transform: scale(1);
      opacity: 1;
    }
    100% {
      transform: scale(0);
      opacity: 0;
    }
  }
  .contact-menu-trigger {
    opacity: 0;
    transition: opacity 0.15s;
  }

  .v-list-item:hover .contact-menu-trigger {
    opacity: 1;
  }

  .contact-menu-delete-item {
    margin: 0 4px;
    border-radius: 8px;
    cursor: pointer;
    user-select: none;
  }

  .contact-menu-delete-item:hover {
    background-color: rgba(var(--v-theme-error), 0.08);
  }
</style>
