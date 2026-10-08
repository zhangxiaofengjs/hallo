<template>
  <div class="h-100 d-flex flex-column">
    <div class="side-list" :class="{ 'side-list--locked': spaceSwitching }">
      <!-- 切空间骨架屏：只在这次重拉确实慢时才出现（见 watcher 里的延迟门控）。
           与列表同构，避免等待期间整列变空 -->
      <div v-if="showSpaceSkeleton" class="side-skeleton" aria-hidden="true">
        <div v-for="group in 3" :key="group" class="side-skeleton__group">
          <div class="side-skeleton__header"></div>
          <div v-for="row in 3" :key="row" class="side-skeleton__row">
            <div class="side-skeleton__avatar"></div>
            <div class="side-skeleton__name"></div>
          </div>
        </div>
      </div>

      <template v-for="userGroup in userGroups" :key="userGroup.type">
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
          <div
            v-for="user in userGroup.users"
            :key="user.uid"
            class="side-item"
            :class="{
              'side-item--active': user.uid === activeChatUid,
              'side-item--unread': (user.unread ?? 0) > 0,
            }"
            @click="handleContactClick(user)"
          >
            <!-- 头像 + 在线状态点 -->
            <div class="side-item__avatar" @click="handleAvatarClick(user, $event)">
              <v-badge
                dot
                :color="colorService.getStatusColor(user)"
                location="bottom right"
                offset-x="2"
                offset-y="0"
              >
                <v-avatar
                  size="32"
                  :color="colorService.getAvatarColor(user.uid)"
                  :text="user.nickname?.substring(0, 1)"
                  :image="resolveAvatarUrl(user.avatar)"
                ></v-avatar>
              </v-badge>
            </div>

            <!-- 昵称 + @提醒 / 新公告 / 心情 -->
            <div class="side-item__body">
              <div class="side-item__name-row">
                <span class="side-item__name">{{ user.nickname }}</span>
                <span
                  v-if="userGroup.type === 'group' && (user.mentionUnread ?? 0) > 0"
                  class="mention-reminder"
                >
                  [@你]
                </span>
                <transition name="badge-pop">
                  <span
                    v-if="userGroup.type === 'group' && (user.announcementUnread ?? 0) > 0"
                    class="announcement-reminder"
                  >
                    [新公告]
                  </span>
                </transition>
                <v-tooltip
                  v-if="user.personalStatus"
                  :text="user.personalSignature || ''"
                  :disabled="!user.personalSignature"
                  location="bottom"
                >
                  <template v-slot:activator="{ props }">
                    <span v-bind="props" class="contact-emoji-status">
                      {{ user.personalStatus }}
                    </span>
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
              </div>
            </div>

            <!-- 右侧：未读角标 + 更多操作（仅好友） -->
            <div class="side-item__extra">
              <transition name="badge-pop">
                <span v-if="user.unread" class="side-item__badge">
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
            </div>
          </div>
        </template>
      </template>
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
  import { useDialogController } from '@/composables/useDialogController'
  import { useToast } from '@/composables/useToast'
  import { USER_GROUP_TYPE_MAP } from '@/constants/userConstant'
  import { UserEventTypeEnum } from '@/enums/eventTypeEnum'
  import { MessageStatus } from '@/enums/messageEnum'
  import { UserEnum, UserGroupEnum, UserStatusEnum } from '@/enums/userEnum'
  import groupService from '@/services/groupService'
  import userService from '@/services/userService'
  import { useLoginUserStore } from '@/stores/loginUserStore'
  import { useNotificationStore } from '@/stores/notificationStore'
  import { useUserCardStore } from '@/stores/userCardStore'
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
  const notificationStore = useNotificationStore()
  const { user: loginUser } = storeToRefs(loginUserStore)
  const websocketStore = useWebSocketStore()
  const userCardStore = useUserCardStore()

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
  // 切空间期间锁住列表交互：新数据到达前旧空间联系人还留在屏上，不能让人点进去
  const spaceSwitching = ref(false)
  // 是否切到骨架屏：只有这次重拉确实慢才会为 true（见 watcher 里的延迟门控）
  const showSpaceSkeleton = ref(false)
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
      // 同步好友 uid 集合（仅好友，供个人档案判断群成员是否已是好友）
      const friendGroup = userGroups.value.find((g) => g.type === UserGroupEnum.FRIEND)
      loginUserStore.setFriendUids(friendGroup?.users.map((u) => u.uid) ?? [])
      // 刷新后守卫因 sessionUids=null 放行的场景：当前活跃聊天已失效则跳回首页
      if (activeChatUid.value && !loginUserStore.sessionUids?.has(activeChatUid.value)) {
        router.push({ path: '/', replace: true })
      }
    } catch (error: any) {
      toast.error(error.message || '加载联系人失败')
    }
  }

  // 接收到 WebSocket 事件时更新联系人列表（好友增删、群成员变动、上下线等）
  const handleEventMessage = (message: any) => {
    if (
      message.eventType === UserEventTypeEnum.FRIEND_REMOVED ||
      message.eventType === UserEventTypeEnum.FRIEND_ADDED
    ) {
      loadContacts()
      // 如果正在与被删联系人聊天，关闭右侧聊天界面
      if (
        message.eventType === UserEventTypeEnum.FRIEND_REMOVED &&
        activeChatUid.value === message.friendUid
      ) {
        router.push('/')
      }
      return
    }

    if (message.eventType === UserEventTypeEnum.GROUP_MEMBER_ADDED) {
      const myUid = loginUser.value?.uid
      const memberUids: string[] = Array.isArray(message.memberUids) ? message.memberUids : []
      if (myUid && memberUids.includes(myUid) && message.operatorUid !== myUid) {
        notificationStore.add({
          type: 'group-added',
          icon: 'mdi-account-multiple-plus-outline',
          content: `${message.operatorNickname || '有人'} 将你加入了「${message.groupName || '群聊'}」`,
        })
      }
      loadContacts()
      return
    }

    if (message.eventType === UserEventTypeEnum.GROUP_MEMBER_REMOVED) {
      const myUid = loginUser.value?.uid
      if (myUid && message.memberUid === myUid) {
        if (activeChatUid.value === message.groupUid) {
          router.push('/')
        }
        if (message.operatorUid !== myUid) {
          notificationStore.add({
            type: 'group-removed',
            icon: 'mdi-account-remove-outline',
            content: `你已被移出群组「${message.groupName || '群聊'}」`,
          })
        }
      }
      loadContacts()
    }
    // 好友在线状态变更
    if (
      message.eventType === UserEventTypeEnum.USER_ONLINE ||
      message.eventType === UserEventTypeEnum.USER_OFFLINE
    ) {
      const status =
        message.eventType === UserEventTypeEnum.USER_ONLINE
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
    if (message.eventType === UserEventTypeEnum.GROUP_UPDATED) {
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
    // 用户头像变更（如机器人头像）：就地更新联系人列表，无需重新拉取
    if (message.eventType === UserEventTypeEnum.USER_AVATAR_UPDATED) {
      for (const group of userGroups.value) {
        const contact = group.users.find((u) => u.uid === message.userUid)
        if (contact) {
          contact.avatar = message.avatar
          break
        }
      }
    }
    // 群公告创建/编辑/删除
    if (
      message.eventType === UserEventTypeEnum.ANNOUNCEMENT_CREATED ||
      message.eventType === UserEventTypeEnum.ANNOUNCEMENT_UPDATED ||
      message.eventType === UserEventTypeEnum.ANNOUNCEMENT_DELETED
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
    const isSelfSent = message.from.uid === loginUser.value?.uid
    // 撤回不增加未读；若撤回的是他人消息，重新取后端未读数以回退原消息贡献
    if (message.status === MessageStatus.RECALLED) {
      if (!isSelfSent) loadContacts()
      return
    }
    // 消息列回复（非广播）不进入主会话流：不动未读数/最后消息时间/置顶排序
    // （回复数 +1 由消息气泡维护，红点由副面板 Tab 维护）
    if (message.threadId != null && !message.broadcast) return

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
              const isNotice = message.content?.some((s) => s.type === 'notice')
              if (!isAnnouncement && !isNotice) {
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

  function onUserStatusChanged(e: Event) {
    const detail = (e as CustomEvent<{ userUid: string; isOnline: boolean }>).detail
    if (!detail?.userUid) return
    const status = detail.isOnline ? UserStatusEnum.ONLINE : UserStatusEnum.OFFLINE
    for (const group of userGroups.value) {
      const contact = group.users.find((u) => u.uid === detail.userUid)
      if (contact) {
        contact.status = status
        break
      }
    }
  }

  let unsubscribeWs: (() => void) | null = null

  onMounted(() => {
    loadContacts()
    window.addEventListener('refresh-contacts', loadContacts)
    window.addEventListener('user-status-changed', onUserStatusChanged)
    unsubscribeWs = websocketStore.subscribe((type, data) => {
      if (type === 'message') handleIncomingMessage(data)
      if (type === 'event') handleEventMessage(data)
    })
  })

  onUnmounted(() => {
    cancelSkeletonTimer()
    window.removeEventListener('refresh-contacts', loadContacts)
    window.removeEventListener('user-status-changed', onUserStatusChanged)
    if (unsubscribeWs) {
      unsubscribeWs()
      unsubscribeWs = null
    }
  })

  // 骨架屏延迟门控：接口常在 1~2 帧内返回，一上来就切骨架等于把"空列一闪"
  // 换成"骨架一闪"——换哪种中间态都一样难看。只有确实要等超过这个时长，
  // 才认为用户会察觉停顿，此时再由骨架屏接手
  const SKELETON_DELAY_MS = 150
  let skeletonTimer: ReturnType<typeof setTimeout> | null = null
  const cancelSkeletonTimer = () => {
    if (skeletonTimer) {
      clearTimeout(skeletonTimer)
      skeletonTimer = null
    }
  }

  // 切换空间：联系人、群组、未读数全部是空间维度数据，必须整份重拉，
  // 否则会把上个空间的会话留在列表里
  watch(
    () => loginUserStore.activeSpaceUid,
    async (spaceUid, previous) => {
      if (spaceUid === previous) return
      // 旧空间联系人先原地留在屏上（只锁交互、不换内容），等新数据到达一次性换掉。
      // 中途不渲染任何中间态：锚点稳定，观感上就是"列表直接换了一批人"
      spaceSwitching.value = true
      loginUserStore.setCurrentChatUser(null)
      cancelSkeletonTimer()
      skeletonTimer = setTimeout(() => {
        skeletonTimer = null
        // 拉取偏慢：这时才收走旧空间联系人，由骨架屏顶住剩下的等待
        userGroups.value = []
        showSpaceSkeleton.value = true
      }, SKELETON_DELAY_MS)
      try {
        await loadContacts()
      } finally {
        cancelSkeletonTimer()
        showSpaceSkeleton.value = false
        spaceSwitching.value = false
      }
    }
  )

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
   * 点击联系人头像：好友 → 弹出只读名片；群组 → 不拦截，继续冒泡进入群聊
   */
  const handleAvatarClick = (user: User, event: MouseEvent) => {
    if (user.type !== UserEnum.USER) return
    event.stopPropagation()
    userCardStore.open(user, 'contact')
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

  // 切空间期间锁住交互：此时旧空间联系人还留在屏上（内容不动才不闪），
  // 但点进去会带着新空间的 X-Space-Uid 去请求旧空间的联系人，所以不许点。
  // 纯交互层——没有任何视觉变化
  .side-list--locked {
    pointer-events: none;
  }

  // ===== 切空间骨架屏 =====
  // 与 .side-subheader / .side-item 同构（缩进、行高、头像尺寸一致，见 @styles/sidebar.less），
  // 让切换期间列表的"形状"保持不变，只把内容换掉，观感上就不是"空了一列"
  .side-skeleton__header {
    height: 12px;
    width: 56px;
    margin: 8px 8px 6px;
    border-radius: 6px;
  }

  .side-skeleton__group:first-child .side-skeleton__header {
    margin-top: 0;
  }

  .side-skeleton__row {
    display: flex;
    align-items: center;
    gap: 8px;
    padding: 6px 10px;
    max-height: 40px;
  }

  .side-skeleton__avatar {
    flex-shrink: 0;
    width: 32px;
    height: 32px;
    border-radius: 50%;
  }

  .side-skeleton__name {
    width: 62%;
    height: 12px;
    border-radius: 6px;
  }

  // 宽度错落，避免整列看着像同一块复制出来的
  .side-skeleton__row:nth-child(odd) .side-skeleton__name {
    width: 46%;
  }

  .side-skeleton__header,
  .side-skeleton__avatar,
  .side-skeleton__name {
    // on-surface 在鲜艳模式下已被整树翻转，此处无需另写覆盖
    background: rgba(var(--v-theme-on-surface), 0.1);
    animation: skeleton-pulse 1.2s ease-in-out infinite;
  }

  @keyframes skeleton-pulse {
    0%,
    100% {
      opacity: 0.55;
    }
    50% {
      opacity: 1;
    }
  }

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

  .announcement-reminder {
    margin-left: 4px;
    font-size: 12px;
    color: #f3543e;
    flex-shrink: 0;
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

  .side-item:hover .contact-menu-trigger,
  .side-item--active .contact-menu-trigger {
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
