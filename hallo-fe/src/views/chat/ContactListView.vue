<template>
  <div class="d-flex align-center">
    <v-text-field
      v-model="searchKeyword"
      class="pt-0 pl-2 pb-2 flex-grow-1 flex-shrink-0"
      label="查找联系人"
      placeholder="输入姓名、昵称或邮件"
      prepend-inner-icon="mdi-magnify"
      color="primary"
      variant="plain"
      hide-details
      clearable
      density="compact"
      single-line
    ></v-text-field>
  </div>
  <v-divider></v-divider>
  <v-list
    :lines="false"
    density="comfortable"
    class="text-left flex-grow-1 overflow-auto h-scrollbar"
  >
    <template v-for="userGroup in filteredUserGroups" :key="userGroup.type">
      <div
        class="d-flex align-center justify-space-between py-2 pl-4 pr-2 group-subheader"
        @click="toggleGroupCollapse(userGroup.type)"
      >
        <div class="d-flex align-center group-subheader-left">
          <v-icon
            :icon="collapsedGroups[userGroup.type] ? 'mdi-chevron-right' : 'mdi-chevron-down'"
            size="18"
            class="mr-2 group-subheader-chevron"
          />
          <v-icon
            :icon="getGroupIcon(userGroup.type)"
            size="18"
            class="mr-2 group-subheader-icon"
          />
          <span>{{ USER_GROUP_TYPE_MAP[userGroup.type] }}</span>
        </div>
        <v-icon
          v-if="userGroup.type === 'group'"
          class="icon-hover-primary"
          @click.stop="showAddGroupDialog = true"
        >
          mdi-account-multiple-plus
        </v-icon>
        <v-icon
          v-if="userGroup.type === 'friend'"
          class="icon-hover-primary"
          @click.stop="showContactOverviewDialog = true"
        >
          mdi-account-plus
        </v-icon>
      </div>
      <template v-if="!collapsedGroups[userGroup.type]">
        <v-list-item
          v-for="user in userGroup.users"
          :key="user.uid"
          @click="handleContactClick(user)"
          :value="user"
          color="primary"
          :class="{ 'unread-item': user.unread }"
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
          <v-list-item-title class="text-truncate" style="font-size: 14px;">
            {{ user.nickname }}
            <!-- 未读@我的红字提醒（仅群聊） -->
            <span
              v-if="userGroup.type === 'group' && (user.mentionUnread ?? 0) > 0"
              class="mention-reminder"
            >[@你]</span>
            <!-- 表情状态：tooltip显示文字 -->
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
                  <span style="font-size: 13px; color: rgb(var(--v-theme-error));">删除</span>
                </div>
              </v-list>
            </v-menu>
          </template>
        </v-list-item>
      </template>
    </template>
  </v-list>

  <contact-overview-dialog
    v-model="showContactOverviewDialog"
    mode="addFriend"
    @confirm="handleAddFriends"
  ></contact-overview-dialog>

  <v-dialog v-model="showAddGroupDialog" max-width="400" persistent>
    <v-card :ref="setDialogCardRef">
      <v-card-title :ref="setTitleRef" style="cursor: move; user-select: none;">添加群组</v-card-title>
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
</template>

<script lang="ts" setup>
  import { useDialogController } from '@/composables/useDialogController'
import groupService from '@/services/groupService'
import userService from '@/services/userService'
import type { User, UserGroup } from '@/types/user'
import '@styles/common.less'

  import ContactOverviewDialog from '@/components/ContactOverviewDialog.vue'
import { useShowYesNoDialog } from '@/composables/useComDialog'
import { useToast } from '@/composables/useToast'
import { USER_GROUP_TYPE_MAP } from '@/constants/userConstant'
import { EventTypeEnum } from '@/enums/eventTypeEnum'
import { MessageStatus } from '@/enums/messageEnum'
import { UserEnum, UserGroupEnum, UserStatusEnum } from '@/enums/userEnum'
import { useLoginUserStore } from '@/stores/loginUserStore'
import { useWebSocketStore } from '@/stores/websocketStore'
import type { Message } from '@/types/message'
import { resolveAvatarUrl } from '@/utils/avatarUtil'
import { isMentioningMe } from '@/utils/mentionUtil'
import colorService from '@/utils/toolUtil'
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
  const searchKeyword = ref('')
  const showAddGroupDialog = ref(false)
  const showContactOverviewDialog = ref(false)
  const newGroupName = ref('')

  // 可拖拽对话框（添加群组）
  const dialogCardRef = ref<HTMLElement | null>(null)
  const titleRef = ref<HTMLElement | null>(null)
  function setDialogCardRef(el: any) { dialogCardRef.value = el instanceof HTMLElement ? el : el?.$el || null }
  function setTitleRef(el: any) { titleRef.value = el instanceof HTMLElement ? el : el?.$el || null }
  const userGroups = ref<UserGroup[]>([])
  const toast = useToast()
  const collapsedGroups = ref<Record<string, boolean>>({})

  const toggleGroupCollapse = (type: string) => {
    collapsedGroups.value[type] = !collapsedGroups.value[type]
  }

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
    if (message.eventType === EventTypeEnum.FRIEND_REMOVED || message.eventType === EventTypeEnum.FRIEND_ADDED) {
      loadContacts()
      // 如果正在与被删联系人聊天，关闭右侧聊天界面
      if (message.eventType === EventTypeEnum.FRIEND_REMOVED && activeChatUid.value === message.friendUid) {
        router.push('/')
      }
    }
    // 好友在线状态变更
    if (message.eventType === EventTypeEnum.USER_ONLINE || message.eventType === EventTypeEnum.USER_OFFLINE) {
      const status = message.eventType === EventTypeEnum.USER_ONLINE ? UserStatusEnum.ONLINE : UserStatusEnum.OFFLINE
      for (const group of userGroups.value) {
        const contact = group.users.find((u) => u.uid === message.userUid)
        if (contact) {
          contact.status = status
          break
        }
      }
    }
  }

  // 接收到消息时更新未读数和排序
  const handleIncomingMessage = (message: Message) => {
    // 撤回消息不影响未读数
    if (message.status === MessageStatus.RECALLED) return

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
              g.unread = (g.unread || 0) + 1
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

  let unsubscribeMessage: (() => void) | null = null
  let unsubscribeEvent: (() => void) | null = null

  onMounted(() => {
    loadContacts()
    window.addEventListener('refresh-contacts', loadContacts)
    unsubscribeMessage = websocketStore.subscribeMessage(handleIncomingMessage)
    unsubscribeEvent = websocketStore.subscribeEvent(handleEventMessage)
  })

  onUnmounted(() => {
    window.removeEventListener('refresh-contacts', loadContacts)
    if (unsubscribeMessage) {
      unsubscribeMessage()
      unsubscribeMessage = null
    }
    if (unsubscribeEvent) {
      unsubscribeEvent()
      unsubscribeEvent = null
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
   *  过滤联系人和群组
   * @returns
   */
  const filteredUserGroups = computed(() => {
    if (!searchKeyword.value) {
      return userGroups.value
    }

    //返回过滤好的联系人和群组
    const filter = searchKeyword.value.toLowerCase()
    return userGroups.value.map((group) => ({
      ...group,
      users: group.users.filter(
        (u) =>
          u.nickname?.toLowerCase().includes(filter) ||
          u.account?.toLowerCase().includes(filter) ||
          u.mail?.toLowerCase().includes(filter)
      ),
    }))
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
    onClose: () => { showAddGroupDialog.value = false },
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

  .group-subheader {
    font-size: 15px;
    font-weight: 500;
    color: rgba(var(--v-theme-on-surface), 0.6);
    background-color: rgba(var(--v-theme-on-surface), 0.04);
    border-bottom: 1px solid rgba(var(--v-theme-on-surface), 0.08);
    cursor: pointer;
    user-select: none;

    .group-subheader-chevron {
      display: none;
    }

    .group-subheader-icon {
      display: inline-flex;
    }

    &:hover {
      .group-subheader-chevron {
        display: inline-flex;
      }

      .group-subheader-icon {
        display: none;
      }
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
