<template>
  <div class="side-list">
    <div
      v-for="conv in displayConversations"
      :key="conv.uid"
      class="side-item"
      :class="{
        'side-item--active': activeChatUid === conv.uid,
        'side-item--unread': (conv.unread ?? 0) > 0,
        'side-item--pinned': isPinned(conv.uid),
      }"
      @click="handleConversationClick(conv)"
    >
      <!-- 头像 + 状态点（群聊不显示状态点） -->
      <div class="side-item__avatar">
        <v-badge
          v-if="conv.type === UserEnum.USER"
          dot
          :color="colorService.getStatusColor(conv)"
          location="bottom right"
          offset-x="6"
          offset-y="0"
        >
          <v-avatar
            size="32"
            :color="colorService.getAvatarColor(conv.uid)"
            :text="conv.nickname?.substring(0, 1) || ''"
            :image="resolveAvatarUrl(conv.avatar)"
          ></v-avatar>
        </v-badge>
        <v-avatar
          v-else
          size="32"
          :color="colorService.getAvatarColor(conv.uid)"
          :text="conv.nickname?.substring(0, 1) || ''"
          :image="resolveAvatarUrl(conv.avatar)"
        ></v-avatar>
      </div>

      <!-- 昵称 + 心情 / 最后消息时间 -->
      <div class="side-item__body">
        <div class="side-item__name-row">
          <v-icon
            v-if="isPinned(conv.uid)"
            icon="mdi-pin"
            size="13"
            class="side-item__pin"
          />
          <span class="side-item__name">{{ conv.nickname }}</span>
          <v-tooltip
            v-if="conv.personalStatus"
            :text="conv.personalSignature || ''"
            :disabled="!conv.personalSignature"
            location="bottom"
          >
            <template v-slot:activator="{ props }">
              <span v-bind="props" class="side-item__mood">{{ conv.personalStatus }}</span>
            </template>
          </v-tooltip>
        </div>
        <div class="side-item__meta-row">
          <span class="side-item__time">{{ compactTime(conv.lastMessageTime) }}</span>
        </div>
      </div>

      <!-- 右侧：置顶标记 + 未读角标 + 更多操作 -->
      <div class="side-item__extra">
        <span v-if="(conv.unread ?? 0) > 0" class="side-item__badge">
          {{ conv.unread! > 99 ? '99+' : conv.unread }}
        </span>
        <v-menu location="end" :close-on-content-click="true" offset="4">
          <template v-slot:activator="{ props: menuProps }">
            <v-btn
              v-bind="menuProps"
              icon="mdi-dots-horizontal"
              variant="text"
              size="small"
              density="comfortable"
              class="side-item__menu"
              @click.stop
            />
          </template>
          <v-list density="compact" class="py-1" min-width="130">
            <v-list-item
              :prepend-icon="isPinned(conv.uid) ? 'mdi-pin-off' : 'mdi-pin'"
              :title="isPinned(conv.uid) ? '取消置顶' : '置顶'"
              @click="togglePin(conv)"
            />
            <v-list-item
              prepend-icon="mdi-delete-outline"
              title="删除会话"
              @click="deleteConversation(conv)"
            />
          </v-list>
        </v-menu>
      </div>
    </div>

    <div v-if="!displayConversations.length" class="side-empty">暂无会话</div>
  </div>
</template>

<script lang="ts" setup>
  import userService from '@/services/userService'
  import { useLoginUserStore } from '@/stores/loginUserStore'
  import { useWebSocketStore } from '@/stores/websocketStore'
  import { UserEnum, UserStatusEnum } from '@/enums/userEnum'
  import { EventTypeEnum } from '@/enums/eventTypeEnum'
  import { MessageStatus } from '@/enums/messageEnum'
  import type { User } from '@/types/user'
  import type { Message } from '@/types/message'
  import { resolveAvatarUrl } from '@/utils/avatarUtil'
  import colorService from '@/utils/toolUtil'
  import { isMentioningMe } from '@/utils/mentionUtil'
  import { storeToRefs } from 'pinia'
  import { computed, onMounted, onUnmounted, ref, watch } from 'vue'
  import { useRoute, useRouter } from 'vue-router'

  const router = useRouter()
  const route = useRoute()
  const loginUserStore = useLoginUserStore()
  const { user: loginUser } = storeToRefs(loginUserStore)
  const websocketStore = useWebSocketStore()

  const activeChatUid = computed(() => route.params.uid as string | undefined)

  /** 全部会话（好友 + 群组，扁平） */
  const conversations = ref<User[]>([])

  // ===== 置顶 / 删除（隐藏）会话：按登录用户持久化到 localStorage =====
  const pinKey = () => `conv-pin-${loginUser.value?.uid ?? 'guest'}`
  const hideKey = () => `conv-hide-${loginUser.value?.uid ?? 'guest'}`

  const pinnedUids = ref<Set<string>>(new Set())
  const hiddenUids = ref<Set<string>>(new Set())

  const loadConvState = () => {
    try {
      pinnedUids.value = new Set(JSON.parse(localStorage.getItem(pinKey()) || '[]'))
      hiddenUids.value = new Set(JSON.parse(localStorage.getItem(hideKey()) || '[]'))
    } catch {
      // 解析失败时忽略，使用空集合
    }
  }

  const persistConvState = () => {
    localStorage.setItem(pinKey(), JSON.stringify([...pinnedUids.value]))
    localStorage.setItem(hideKey(), JSON.stringify([...hiddenUids.value]))
  }

  const isPinned = (uid: string) => pinnedUids.value.has(uid)

  const togglePin = (user: User) => {
    if (pinnedUids.value.has(user.uid)) {
      pinnedUids.value.delete(user.uid)
    } else {
      pinnedUids.value.add(user.uid)
    }
    persistConvState()
  }

  const deleteConversation = (user: User) => {
    hiddenUids.value.add(user.uid)
    persistConvState()
  }

  const loadConversations = async () => {
    const groups = await userService.getLoginUserGroups()
    // 同步有效会话 uid 到 store（用于导航守卫）
    const uids = groups.flatMap((g) => g.users.map((u) => u.uid))
    loginUserStore.setSessionUids(uids)

    const all = groups.flatMap((g) => g.users)
    all.sort((a, b) => (b.lastMessageTime || 0) - (a.lastMessageTime || 0))
    conversations.value = all
  }

  /** 展示列表：仅显示发生过对话的会话，排除已删除的；置顶优先，再按最后消息时间倒序 */
  const displayConversations = computed(() => {
    const withChat = conversations.value.filter((c) => c.lastMessageTime)
    const visible = withChat.filter((c) => !hiddenUids.value.has(c.uid))
    return [...visible].sort((a, b) => {
      const ap = pinnedUids.value.has(a.uid) ? 1 : 0
      const bp = pinnedUids.value.has(b.uid) ? 1 : 0
      if (ap !== bp) return bp - ap
      return (b.lastMessageTime || 0) - (a.lastMessageTime || 0)
    })
  })

  // 接收到 WebSocket 事件：好友增删、上下线实时同步
  const handleEventMessage = (message: any) => {
    if (message.eventType === EventTypeEnum.FRIEND_REMOVED || message.eventType === EventTypeEnum.FRIEND_ADDED) {
      loadConversations()
    }
    // 好友在线状态变更（绿点实时更新）
    if (message.eventType === EventTypeEnum.USER_ONLINE || message.eventType === EventTypeEnum.USER_OFFLINE) {
      const status = message.eventType === EventTypeEnum.USER_ONLINE ? UserStatusEnum.ONLINE : UserStatusEnum.OFFLINE
      const target = conversations.value.find((u) => u.uid === message.userUid)
      if (target) {
        target.status = status
      }
    }
    // 群信息变更（名称/头像）→ 实时更新对应会话
    if (message.eventType === EventTypeEnum.GROUP_UPDATED) {
      const g = conversations.value.find((u) => u.uid === message.groupUid)
      if (g) {
        g.nickname = message.name
        g.avatar = message.avatar ?? undefined
      }
    }
  }

  // 接收到消息：更新未读数与最后消息时间并重新排序
  const handleIncomingMessage = (message: Message) => {
    if (message.status === MessageStatus.RECALLED) return
    // 消息列回复（非广播）不进入主会话流：不动未读数/最后消息时间/置顶排序
    // （回复数 +1 由消息气泡维护，红点由副面板 Tab 维护）
    if (message.threadId != null && !message.broadcast) return
    const isSelfSent = message.from.uid === loginUser.value?.uid
    let contactUid: string | undefined

    if (message.to.type === UserEnum.USER) {
      contactUid = isSelfSent ? message.to.uid : message.from.uid
      const isActiveChat = contactUid === activeChatUid.value
      const contact = conversations.value.find((u) => u.uid === contactUid)
      if (contact) {
        if (!isSelfSent && !isActiveChat) {
          contact.unread = (contact.unread || 0) + 1
        }
        contact.lastMessageTime = message.timestamp
      }
    } else if (message.to.type === UserEnum.GROUP) {
      contactUid = message.to.uid
      const isActiveChat = contactUid === activeChatUid.value
      const g = conversations.value.find((u) => u.uid === contactUid)
      if (g) {
        if (!isSelfSent && !isActiveChat) {
          g.unread = (g.unread || 0) + 1
          if (isMentioningMe(message.content, loginUser.value?.uid)) {
            g.mentionUnread = (g.mentionUnread || 0) + 1
          }
        }
        g.lastMessageTime = message.timestamp
      }
    }

    // 消息会让会话重新排序；被删除的会话收到新消息后自动恢复显示
    if (contactUid && hiddenUids.value.has(contactUid)) {
      hiddenUids.value.delete(contactUid)
      persistConvState()
    }
    conversations.value = [...conversations.value].sort(
      (a, b) => (b.lastMessageTime || 0) - (a.lastMessageTime || 0)
    )
  }

  // 进入聊天时清除该会话未读数
  const clearUnread = (uid: string) => {
    const target = conversations.value.find((u) => u.uid === uid)
    if (target) {
      target.unread = 0
      target.mentionUnread = 0
    }
  }

  const handleConversationClick = (user: User) => {
    loginUserStore.setCurrentChatUser(user)
    router.push({
      path: `/chat/${user.type}/${user.uid}`,
    })
  }

  /** 紧凑时间：今天→HH:mm，昨天→"昨天"，今年→M/D，更早→YYYY/M/D */
  const compactTime = (epochMs?: number): string => {
    if (!epochMs) return ''
    const d = new Date(epochMs)
    const now = new Date()
    const pad = (n: number) => String(n).padStart(2, '0')
    const isSameDay =
      d.getFullYear() === now.getFullYear() &&
      d.getMonth() === now.getMonth() &&
      d.getDate() === now.getDate()
    if (isSameDay) return `${pad(d.getHours())}:${pad(d.getMinutes())}`

    const y = new Date(now)
    y.setDate(now.getDate() - 1)
    const isYesterday =
      d.getFullYear() === y.getFullYear() &&
      d.getMonth() === y.getMonth() &&
      d.getDate() === y.getDate()
    if (isYesterday) return '昨天'

    if (d.getFullYear() === now.getFullYear()) return `${d.getMonth() + 1}/${d.getDate()}`
    return `${d.getFullYear()}/${d.getMonth() + 1}/${d.getDate()}`
  }

  let unsubscribeWs: (() => void) | null = null

  onMounted(() => {
    loadConversations()
    loadConvState()
    window.addEventListener('refresh-contacts', loadConversations)
    unsubscribeWs = websocketStore.subscribe((type, data) => {
      if (type === 'message') handleIncomingMessage(data)
      if (type === 'event') handleEventMessage(data)
    })
  })

  onUnmounted(() => {
    window.removeEventListener('refresh-contacts', loadConversations)
    if (unsubscribeWs) {
      unsubscribeWs()
      unsubscribeWs = null
    }
  })

  // 进入聊天时清除未读数
  watch(activeChatUid, (uid) => {
    if (uid) clearUnread(uid)
  })
</script>
