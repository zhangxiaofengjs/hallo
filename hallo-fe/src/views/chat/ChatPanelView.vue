<template>
  <v-container
    fluid
    class="h-100 pa-0 d-flex flex-column position-relative"
    @dragover="handleDragOver"
    @dragleave="handleDragLeave"
    @drop="handleDrop"
  >
    <!-- 拖拽区域提示 -->
    <div v-if="isDragover" class="drag-overlay d-flex flex-column justify-center align-center">
      <v-icon icon="mdi-cloud-upload" size="64" class="mb-3" />
      <div class="text-h5 font-weight-bold mb-1">释放以发送文件</div>
      <div class="text-body-1">支持图片、文档、压缩包等任意文件</div>
    </div>
    <!-- 聊天头部 -->
    <v-card flat :loading="isLoadingMessage" class="d-flex flex-column h-100">
      <v-card-title class="pa-2 d-flex align-center flex-grow-0 flex-shrink-0">
        <div class="flex-grow-1">
          <div class="text-h6 text-left text-truncate">{{ props.user?.nickname }}</div>
          <div
            v-if="props.user?.status !== undefined"
            class="text-caption text-medium-emphasis text-left"
          >
            <template v-if="isGroup">[在线]{{ userOnlineCount }}/{{ userTotalCount }}</template>
            <span v-else>[{{ i8nService.text(props.user?.status) }}]</span>
          </div>
        </div>
        <v-btn
          v-if="isGroup"
          class="icon-hover-gold"
          icon="mdi-account-group"
          color="primary"
          variant="text"
          @click="openUsersDialog"
        />
        <v-btn
          v-if="isGroup"
          class="icon-hover-gold"
          icon="mdi-bullhorn"
          color="primary"
          variant="text"
          @click="openAnnouncementListDialog"
        />
      </v-card-title>
      <v-divider></v-divider>
      <!-- 群公告横幅 -->
      <GroupAnnouncementBanner
        v-if="isGroup"
        :items="unreadAnnouncements"
        @view="handleViewAnnouncement"
        @read="handleReadAnnouncement"
      />
      <!-- 消息列表 -->
      <v-card-text
        ref="messageListContainerRef"
        class="pa-0 overflow-y-auto flex-1-1-0 h-scrollbar"
        @scroll="handleScroll"
      >
        <!-- 顶部状态提示：始终占位，避免出现/消失时页面抖动 -->
        <div class="d-flex justify-center align-center" style="min-height: 36px">
          <span v-show="isLoadingOlder" class="loading-indicator-text">消息加载中...</span>
          <span
            v-show="!hasMoreOlder && hasTriedLoadOlder && !isLoadingOlder"
            class="loading-indicator-text"
          >
            消息已到顶部
          </span>
        </div>
        <v-list class="pa-0">
          <template v-for="item in displayItems" :key="item.key">
            <!-- 时间分割线 -->
            <div
              v-if="item.type === 'time-separator'"
              class="d-flex align-center justify-center py-2"
            >
              <span class="date-separator-text">{{ item.time }}</span>
            </div>
            <!-- 消息项 -->
            <v-list-item v-else class="pl-2 pr-2 pt-1 pb-1">
              <!-- 已撤回的消息 -->
              <div
                v-if="item.message.status === MessageStatus.RECALLED"
                class="d-flex justify-center"
              >
                <v-card flat class="recalled-card" style="max-width: fit-content">
                  <v-card-text class="py-1 px-3 text-caption text-grey text-center">
                    <template v-if="item.message.from.uid === loginUser?.uid">
                      你撤回了一条消息
                      <span
                        v-if="canReEdit(item.message)"
                        class="recalled-reedit-link"
                        @click="reEditMessage(item.message)"
                      >
                        重新编辑
                      </span>
                    </template>
                    <template v-else-if="item.message.to.type === UserEnum.GROUP">
                      {{ item.message.from.nickname }} 撤回了一条消息
                    </template>
                    <template v-else>对方撤回了一条消息</template>
                  </v-card-text>
                </v-card>
              </div>
              <!-- 自己发送的消息（右对齐） -->
              <div
                v-else-if="item.message.from.uid === loginUser?.uid"
                class="d-flex align-start justify-end message-row"
              >
                <div class="d-flex flex-column align-end flex-grow-1">
                  <v-card
                    flat
                    class="message-card message-sent"
                    @contextmenu.prevent="openMessageContextMenu($event, item.message)"
                  >
                    <v-card-text class="pt-2 pl-3 pr-3 pb-2">
                      <!-- TEXT 消息 -->
                      <div
                        v-if="item.message.messageType === MessageType.TEXT"
                        class="text-body-2 message-text"
                      >
                        <template v-for="(segment, i) in parseUrls(item.message.content)" :key="i">
                          <a
                            v-if="segment.type === 'url'"
                            :href="segment.value"
                            target="_blank"
                            rel="noopener noreferrer"
                            class="message-link"
                          >
                            {{ segment.value }}
                          </a>
                          <span v-else>{{ segment.value }}</span>
                        </template>
                        <v-icon
                          v-if="item.message.sendStatus !== undefined"
                          :icon="
                            item.message.sendStatus === SendStatus.SENDING
                              ? 'mdi-sync'
                              : item.message.sendStatus === SendStatus.SEND_SUCCESS
                                ? 'mdi-check-circle'
                                : 'mdi-close-circle'
                          "
                          :class="{ rotating: item.message.sendStatus === SendStatus.SENDING }"
                          color="grey-lighten-1"
                          size="x-small"
                          class="ml-1"
                        />
                      </div>
                      <!-- IMAGE 消息 -->
                      <MessageImageBubble
                        v-else-if="item.message.messageType === MessageType.IMAGE"
                        :attachment="item.attachment"
                        @click="openLightbox(item.message)"
                      />
                      <!-- FILE 消息 -->
                      <MessageFileCard
                        v-else-if="item.message.messageType === MessageType.FILE"
                        :attachment="item.attachment"
                      />
                      <!-- 未知类型兜底 -->
                      <div v-else class="text-body-2 text-grey">
                        {{ item.message.content }}
                      </div>
                    </v-card-text>
                  </v-card>
                </div>
                <div class="pl-2">
                  <v-avatar
                    :color="toolService.getAvatarColor(item.message.from.uid)"
                    :text="item.message.from.nickname?.substring(0, 1) || ''"
                    :image="resolveAvatarUrl(loginUser?.avatar)"
                    size="33"
                    class="text-h6"
                  ></v-avatar>
                </div>
              </div>
              <!-- 对方发送的消息（左对齐） -->
              <div v-else class="d-flex align-start message-row">
                <div class="pr-2">
                  <v-avatar
                    :color="toolService.getAvatarColor(item.message.from.uid)"
                    :text="item.message.from.nickname?.substring(0, 1) || ''"
                    :image="resolveAvatarUrl(item.message.from.avatar)"
                    size="33"
                    class="text-h6"
                  ></v-avatar>
                </div>
                <div class="d-flex flex-column align-start flex-grow-1">
                  <!-- 群聊：对方名字左对齐（分组第一条消息） -->
                  <div v-if="isGroup" class="text-caption text-grey mb-1 mt-n1">
                    {{ item.message.from.nickname }}
                  </div>
                  <div class="received-bubble-wrapper">
                    <v-card
                      flat
                      class="message-card message-received"
                      @contextmenu.prevent="openMessageContextMenu($event, item.message)"
                    >
                      <v-card-text class="pt-2 pl-3 pr-3 pb-2">
                        <!-- TEXT 消息 -->
                        <div
                          v-if="item.message.messageType === MessageType.TEXT"
                          class="text-body-2 message-text"
                        >
                          <template
                            v-for="(segment, i) in parseUrls(item.message.content)"
                            :key="i"
                          >
                            <a
                              v-if="segment.type === 'url'"
                              :href="segment.value"
                              target="_blank"
                              rel="noopener noreferrer"
                              class="message-link"
                            >
                              {{ segment.value }}
                            </a>
                            <span v-else>{{ segment.value }}</span>
                          </template>
                        </div>
                        <!-- IMAGE 消息 -->
                        <MessageImageBubble
                          v-else-if="item.message.messageType === MessageType.IMAGE"
                          :attachment="item.attachment"
                          @click="openLightbox(item.message)"
                        />
                        <!-- FILE 消息 -->
                        <MessageFileCard
                          v-else-if="item.message.messageType === MessageType.FILE"
                          :attachment="item.attachment"
                        />
                        <!-- 未知类型兜底 -->
                        <div v-else class="text-body-2 text-grey">
                          {{ item.message.content }}
                        </div>
                      </v-card-text>
                    </v-card>
                  </div>
                </div>
              </div>
            </v-list-item>
          </template>
        </v-list>
        <!-- 加载更新消息的指示器 -->
        <div v-if="isLoadingNewer" class="d-flex justify-center py-4">
          <span class="loading-indicator-text">消息加载中...</span>
        </div>
      </v-card-text>
      <!-- 消息输入区 -->
      <ChatInputArea
        ref="chatInputAreaRef"
        v-model="messageInput"
        :pending-files="pendingFiles"
        :uploading="uploading"
        :upload-progress="uploadProgress"
        @send="sendMessage"
        @file-add="addPendingFiles"
        @file-remove="removePendingFile"
      />
    </v-card>
  </v-container>
  <image-lightbox
    v-model="showLightbox"
    :images="lightboxImages"
    :initial-index="lightboxIndex"
    @edit="openEditorFromLightbox"
  />
  <!-- 表情包 -->
  <emoji-picker v-model="showEmojiPicker" @select="handleEmojiSelect" />
  <!-- 群成员一览对话框 -->
  <GroupUsersDialog
    v-model="showUsersDialog"
    :users="groupUsers"
    @add="showAddUserToGroupDialog"
    @remove="handleRemoveGroupUser"
  />
  <!-- 联系人一览对话框（添加成员） -->
  <contact-overview-dialog
    v-model="showUserListDialog"
    mode="addToGroup"
    :exclude-uids="existingGroupMemberUids"
    @confirm="handleAddUsersToGroup"
  ></contact-overview-dialog>
  <!-- 转发消息 -->
  <contact-overview-dialog
    v-model="showForwardDialog"
    mode="forward"
    :exclude-uids="loginUser?.uid ? [loginUser.uid] : []"
    @confirm="handleForwardConfirm"
  ></contact-overview-dialog>
  <!-- 消息右键菜单 -->
  <div
    class="message-context-menu-anchor"
    :style="{ left: `${contextMenu.x}px`, top: `${contextMenu.y}px` }"
  >
    <v-menu
      v-model="contextMenu.show"
      activator="parent"
      location="bottom start"
      :close-on-content-click="true"
      min-width="120"
    >
      <div class="recall-context-menu">
        <div
          v-if="contextMenu.message && canForwardMessage(contextMenu.message)"
          class="recall-menu-item"
          @click="handleContextForward"
        >
          <v-icon icon="mdi-share" size="15" class="recall-menu-icon" />
          <span class="recall-menu-label">转发</span>
        </div>
        <div
          v-if="contextMenu.message && canRecall(contextMenu.message)"
          class="recall-menu-item"
          @click="recallContextMessage"
        >
          <v-icon icon="mdi-arrow-u-left-top-bold" size="15" class="recall-menu-icon" />
          <span class="recall-menu-label">撤回</span>
          <span class="recall-menu-shortcut">Ctrl+Z</span>
        </div>
      </div>
    </v-menu>
  </div>
  <!-- 单条公告查看对话框 -->
  <GroupAnnouncementDetailDialog
    v-model="showAnnouncementDetailDialog"
    :item="selectedAnnouncement"
    @update="handleUpdateAnnouncement"
    @delete="handleDeleteAnnouncement"
    @pin="handleTogglePin"
  />
  <!-- 公告列表对话框 -->
  <GroupAnnouncementListDialog
    v-model="showAnnouncementListDialog"
    :items="announcements"
    @create-click="handleCreateClick"
    @update="handleUpdateAnnouncement"
    @delete="handleDeleteAnnouncement"
    @pin="handleTogglePin"
    @read="handleReadAnnouncement"
    @read-all="handleReadAll"
    @read-status="handleShowReadStatus"
    @view="handleViewAnnouncement"
    @close="handleCloseAnnouncementListDialog"
  />
  <!-- 新建公告弹窗 -->
  <GroupAnnouncementCreateDialog v-model="showCreateDialog" @confirm="handleCreateAnnouncement" />
  <!-- 已读状态明细弹窗 -->
  <GroupAnnouncementReadStatusDialog
    v-model="showReadStatusDialog"
    :group-uid="props.user?.uid || ''"
    :announcement-id="readStatusAnnouncementId"
  />
</template>
<script lang="ts" setup>
  import ContactOverviewDialog from '@/components/ContactOverviewDialog.vue'
  import EmojiPicker from '@/components/EmojiPickerComponent.vue'
  import ImageLightbox from '@/components/ImageLightbox.vue'
  import { useToast } from '@/composables/useToast'
  import { EventTypeEnum } from '@/enums/eventTypeEnum'
  import { MessageStatus, MessageType, SendStatus } from '@/enums/messageEnum'
  import { UserEnum, UserStatusEnum } from '@/enums/userEnum'
  import groupService from '@/services/groupService'
  import messageService from '@/services/messageService'
  import { useLoginUserStore } from '@/stores/loginUserStore'
  import { useWebSocketStore } from '@/stores/websocketStore'
  import { type FileAttachment, type Message } from '@/types/message'
  import { type User } from '@/types/user'
  import { resolveAvatarUrl } from '@/utils/avatarUtil'
  import i8nService from '@/utils/i8nUtil'
  import toolService from '@/utils/toolUtil'
  import ChatInputArea from '@/views/chat/components/ChatInputArea.vue'
  import MessageFileCard from '@/views/chat/components/file/MessageFileCard.vue'
  import MessageImageBubble from '@/views/chat/components/file/MessageImageBubble.vue'
  import GroupAnnouncementBanner from '@/views/chat/components/group/AnnouncementBanner.vue'
  import GroupAnnouncementCreateDialog from '@/views/chat/components/group/AnnouncementCreateDialog.vue'
  import GroupAnnouncementDetailDialog from '@/views/chat/components/group/AnnouncementDetailDialog.vue'
  import GroupAnnouncementListDialog from '@/views/chat/components/group/AnnouncementListDialog.vue'
  import GroupAnnouncementReadStatusDialog from '@/views/chat/components/group/AnnouncementReadStatusDialog.vue'
  import GroupUsersDialog from '@/views/chat/components/group/UsersDialog.vue'
  import { useFileUpload } from '@/views/chat/composables/file/useFileUpload'
  import { useAnnouncements as useGroupAnnouncements } from '@/views/chat/composables/group/useAnnouncements'
  import { useUsers as useGroupUsers } from '@/views/chat/composables/group/useUsers'
  import { useMessageDisplay } from '@/views/chat/composables/useMessageDisplay'
  import { useMessageRecall } from '@/views/chat/composables/useMessageRecall'
  import '@styles/common.less'
  import { storeToRefs } from 'pinia'
  import { computed, nextTick, onMounted, onUnmounted, ref, watch } from 'vue'
  import { useRouter } from 'vue-router'
  import { type VCardText } from 'vuetify/components'
  const props = defineProps<{
    user: User | undefined
  }>()
  const loginUserStore = useLoginUserStore()
  const { user: loginUser } = storeToRefs(loginUserStore)
  const websocketStore = useWebSocketStore()
  const toast = useToast()

  const showToastError = (error: any, fallback: string) => {
    toast.error(error?.message || fallback)
  }
  // 文件上传（composable）
  const {
    pendingFiles,
    uploading,
    uploadProgress,
    isDragover,
    addPendingFiles,
    removePendingFile,
    handleDragOver,
    handleDragLeave,
    handleDrop,
    uploadSingleFile,
    removeProcessedFiles,
  } = useFileUpload(
    () => props.user,
    () => loginUser.value
  )
  const isGroup = computed(() => props.user?.type === UserEnum.GROUP)
  // 表情选择器显示状态
  const showEmojiPicker = ref(false)
  // 选中表情后插入到输入框
  const handleEmojiSelect = (emoji: string) => {
    const current = messageInput.value || ''
    messageInput.value = current + emoji
  }

  // 解析文本中的 URL，返回文字和链接的片段数组
  interface TextSegment {
    type: 'text' | 'url'
    value: string
  }

  const URL_REGEX = /(https?:\/\/[^\s]+)/g

  const parseUrls = (text: string): TextSegment[] => {
    const parts: TextSegment[] = []
    let lastIndex = 0
    let match: RegExpExecArray | null
    while ((match = URL_REGEX.exec(text)) !== null) {
      if (match.index > lastIndex) {
        parts.push({ type: 'text', value: text.slice(lastIndex, match.index) })
      }
      parts.push({ type: 'url', value: match[1] })
      lastIndex = URL_REGEX.lastIndex
    }
    if (lastIndex < text.length) {
      parts.push({ type: 'text', value: text.slice(lastIndex) })
    }
    return parts
  }

  const router = useRouter()
  // ========== 群成员 ==========
  const {
    showUsersDialog,
    groupUsers,
    showUserListDialog,
    userOnlineCount,
    userTotalCount,
    loadUserStatus,
    openUsersDialog,
    showAddUserToGroupDialog,
    handleRemoveGroupUser,
  } = useGroupUsers({
    groupUid: () => props.user?.uid,
    loginUserUid: () => loginUser.value?.uid,
    showError: (error: any) => showToastError(error, '群成员操作失败'),
    onSelfRemoved: () => {
      window.dispatchEvent(new CustomEvent('refresh-contacts'))
      router.push('/')
    },
  })
  // 当前群组已有成员的 UID 列表
  const existingGroupMemberUids = computed(() => groupUsers.value.map((m) => m.uid))
  // 添加选中联系人到当前群组
  const handleAddUsersToGroup = async (users: User[]) => {
    try {
      const uids = users.map((u) => u.uid)
      await groupService.addUsersToGroup(props.user!.uid, uids)
      showUserListDialog.value = false
      // 刷新群成员列表
      groupUsers.value = await groupService.getGroupUsers(props.user!.uid)
      updateUserStatus(groupUsers.value)
    } catch (error: any) {
      showToastError(error, '添加群成员失败')
    }
  }
  const updateUserStatus = (users: User[]) => {
    userOnlineCount.value = users.filter((m) => m.status === UserStatusEnum.ONLINE).length
    userTotalCount.value = users.length
  }
  // ========== 群公告 ==========
  const {
    showAnnouncementListDialog,
    showAnnouncementDetailDialog,
    selectedAnnouncement,
    unreadAnnouncements,
    announcements,
    showCreateDialog,
    showReadStatusDialog,
    readStatusAnnouncementId,
    handleShowReadStatus,
    loadUnreadAnnouncements,
    handleViewAnnouncement,
    handleReadAnnouncement,
    openAnnouncementListDialog,
    handleCloseAnnouncementListDialog,
    handleReadAll,
    handleCreateClick,
    handleCreateAnnouncement,
    handleUpdateAnnouncement,
    handleDeleteAnnouncement,
    handleTogglePin,
  } = useGroupAnnouncements({
    groupUid: () => props.user?.uid,
    showError: (error: any) => showToastError(error, '群公告操作失败'),
  })
  // 当前的消息列表（原始数据，用于查找、图片灯箱等）
  const messages = ref<Message[]>([])

  // 时间分割线 + 视觉分组的显示列表（增量更新）
  const {
    displayItems,
    replaceAll,
    appendMessage,
    prependMessages,
    appendMessages,
    updateMessage,
  } = useMessageDisplay()

  const showLightbox = ref(false)
  const lightboxImages = ref<Message[]>([])
  const lightboxIndex = ref(0)

  /** 从消息中解析附件 */
  const resolveAttachment = (msg: Message): FileAttachment => {
    return (
      msg.file ||
      (() => {
        try {
          return JSON.parse(msg.content) as FileAttachment
        } catch {
          return { url: '', fileName: 'unknown', fileSize: 0, mimeType: 'application/octet-stream' }
        }
      })()
    )
  }

  // 打开灯箱
  const openLightbox = (message: Message) => {
    // 过滤出有有效图片URL的消息（排除破图/不存在的图）
    const allImages = messages.value.filter(
      (m) => m.messageType === MessageType.IMAGE && resolveAttachment(m).url
    )
    if (allImages.length === 0) return
    // 优先按 uid 匹配（需 uid 存在，避免 undefined === undefined 误匹配到第一条）；
    // uid 不存在时兜底按 id 匹配（仅 id > 0 的已持久化消息）
    const currentIndex = allImages.findIndex(
      (m) => (message.uid && m.uid === message.uid) || (message.id > 0 && m.id === message.id)
    )
    lightboxImages.value = allImages
    lightboxIndex.value = currentIndex >= 0 ? currentIndex : 0
    showLightbox.value = true
  }

  // 打开图片编辑器（从图片灯箱）—— 委托给 ChatInputArea
  const chatInputAreaRef = ref<InstanceType<typeof ChatInputArea>>()
  const openEditorFromLightbox = (message: Message) => {
    const attachment = resolveAttachment(message)
    if (!attachment.url) return
    showLightbox.value = false
    chatInputAreaRef.value?.openEditor(attachment.url, attachment.fileName)
  }

  // 取消订阅函数
  let unsubscribeMessage: (() => void) | null = null
  let unsubscribeEvent: (() => void) | null = null
  // 防抖的已读回执，300ms 内的多次调用合并为一次
  let readReceiptTimer: ReturnType<typeof setTimeout> | null = null
  const sendReadReceiptDebounced = (lastReadMessageId?: number) => {
    if (!props.user?.uid || !loginUser.value) return
    const targetType = isGroup.value ? 'group' : 'user'
    if (readReceiptTimer) clearTimeout(readReceiptTimer)
    readReceiptTimer = setTimeout(() => {
      websocketStore.sendReadReceipt(
        props.user!.uid,
        loginUser.value!.uid,
        targetType,
        lastReadMessageId
      )
      readReceiptTimer = null
    }, 300)
  }
  // 获取当前消息列表中最后一条已持久化消息的 ID
  const getLastPersistedMessageId = (): number | undefined => {
    for (let i = messages.value.length - 1; i >= 0; i--) {
      if (messages.value[i].id > 0) return messages.value[i].id
    }
    return undefined
  }
  // 是否正在加载消息
  const isLoadingMessage = ref<boolean>(false)
  // 分页相关状态
  const PAGE_SIZE = 20
  const hasMoreOlder = ref(true)
  const hasMoreNewer = ref(false)
  const isLoadingOlder = ref(false)
  const isLoadingNewer = ref(false)
  const hasTriedLoadOlder = ref(false)
  // 滚动区域
  const messageListContainerRef = ref<VCardText>()
  // 获取当前联系人的输入框内容
  const messageInput = computed({
    get: () => {
      return props.user?.uid ? messageInputs.value[props.user?.uid] || '' : ''
    },
    set: (value: string) => {
      if (props.user?.uid) {
        messageInputs.value[props.user?.uid] = value
      }
    },
  })
  // 为每个联系人维护独立的输入框状态
  const messageInputs = ref<Record<string, string>>({})

  // ========== 右键转发 ==========
  const showForwardDialog = ref(false)
  const forwardingMessage = ref<Message | null>(null)
  const contextMenu = ref<{
    show: boolean
    x: number
    y: number
    message: Message | null
  }>({
    show: false,
    x: 0,
    y: 0,
    message: null,
  })

  // 鼠标滚轮滚动时关闭右键菜单
  const handleGlobalWheel = () => {
    if (contextMenu.value.show) {
      contextMenu.value.show = false
    }
  }

  const canForwardMessage = (message: Message | null) => {
    if (!message) return false
    // 未落库或已撤回不可转发
    if (!message.id || message.id <= 0) return false
    if (message.status === 1) return false
    return true
  }

  /** 转发时统一取出文件 uid，避免历史消息 content 已是 JSON 再次包装 */
  const resolveForwardContent = (original: Message): string => {
    if (original.messageType === MessageType.IMAGE || original.messageType === MessageType.FILE) {
      if (original.file?.fileUid) {
        return original.file.fileUid
      }
      try {
        const parsed = JSON.parse(original.content) as { fileUid?: string }
        if (parsed?.fileUid) {
          return parsed.fileUid
        }
      } catch {
        // ignore
      }
    }
    return original.content
  }

  const openMessageContextMenu = (event: MouseEvent, message: Message) => {
    contextMenu.value = {
      show: false,
      x: event.clientX,
      y: event.clientY,
      message,
    }
    // 先关掉再打开，确保菜单锚点坐标更新后重新定位
    nextTick(() => {
      contextMenu.value.show = true
    })
  }

  const handleContextForward = () => {
    const message = contextMenu.value.message
    contextMenu.value.show = false
    if (!canForwardMessage(message)) {
      toast.info('该消息暂不可转发')
      return
    }
    forwardingMessage.value = message
    showForwardDialog.value = true
  }

  const handleForwardConfirm = async (targets: User[]) => {
    const original = forwardingMessage.value
    forwardingMessage.value = null
    if (!original || !loginUser.value || targets.length === 0) {
      return
    }

    let successCount = 0
    for (const target of targets) {
      try {
        const forwarded: Message = {
          id: 0,
          uid: toolService.getUuid(),
          from: loginUser.value,
          to: target,
          messageType: original.messageType,
          content: resolveForwardContent(original),
          file: original.file,
          timestamp: Date.now(),
          sendStatus: SendStatus.SENDING,
        }
        await websocketStore.sendMessage(forwarded)
        // 转发给当前会话时，本地立即展示
        if (target.uid === props.user?.uid) {
          messages.value.push(forwarded)
          appendMessage(forwarded)
          scrollToBottom()
        }
        successCount++
      } catch (error) {
        console.error('转发失败', error)
      }
    }

    if (successCount > 0) {
      toast.success(`已转发给 ${successCount} 个会话`)
    } else {
      toast.error('转发失败，请重试')
    }
  }

  // ========== 消息撤回（composable 封装） ==========
  const {
    canRecall,
    canReEdit,
    recallMessage,
    reEditMessage: doReEdit,
  } = useMessageRecall({
    loginUser: () => loginUser.value,
    peerUser: () => props.user,
    messageInput,
    addPendingFiles,
    sendRecallRequest: (payload) => websocketStore.sendRecallRequest(payload),
  })

  /** 重新编辑：恢复内容后将焦点移到输入框 */
  const reEditMessage = async (message: Message) => {
    await doReEdit(message)
    nextTick(() => chatInputAreaRef.value?.focusInput())
  }

  const recallContextMessage = () => {
    if (contextMenu.value.message && canRecall(contextMenu.value.message)) {
      recallMessage(contextMenu.value.message)
    }
    contextMenu.value.show = false
  }
  const handleContextMenuKeydown = (e: KeyboardEvent) => {
    if (!contextMenu.value.show) return
    if (e.key === 'Escape') {
      contextMenu.value.show = false
      return
    }
    if ((e.ctrlKey || e.metaKey) && e.key.toLowerCase() === 'z') {
      if (!contextMenu.value.message || !canRecall(contextMenu.value.message)) return
      e.preventDefault()
      recallContextMessage()
    }
  }

  // 发送消息
  const sendMessage = async () => {
    const content = messageInput.value.trim()
    const hasFiles = pendingFiles.value.length > 0

    if (!content && !hasFiles) {
      return
    }

    // 先上传并发送文件
    const processed: number[] = [] // 已成功处理的文件索引
    if (hasFiles) {
      uploading.value = true
      uploadProgress.value = 0

      for (let i = 0; i < pendingFiles.value.length; i++) {
        try {
          uploadProgress.value = 0
          const fileMessage = await uploadSingleFile(pendingFiles.value[i])
          messages.value.push(fileMessage)
          appendMessage(fileMessage)
          await websocketStore.sendMessage(fileMessage)
          processed.push(i)
        } catch (e) {
          // 某个文件上传失败，保留剩余文件在 pending 中，停止继续
          break
        }
      }

      // 从后往前删除已成功处理的文件（释放 objectURL）
      removeProcessedFiles(processed)

      uploading.value = false
      uploadProgress.value = 0

      // 如果有文件上传失败，显示错误，不发送文本
      if (processed.length === 0 && hasFiles) {
        toast.error('文件上传失败，请重试')
        return
      }
    }

    // 发送文本（如果有）
    if (content) {
      try {
        const textMessage: Message = {
          id: 0,
          uid: toolService.getUuid(),
          from: loginUser.value!,
          to: props.user!,
          messageType: MessageType.TEXT,
          content: content,
          timestamp: Date.now(),
          sendStatus: SendStatus.SENDING,
        }
        messages.value.push(textMessage)
        appendMessage(textMessage)
        await websocketStore.sendMessage(textMessage)
      } catch (error: any) {
        showToastError(error, '发送消息失败')
      }
    }

    messageInput.value = ''
    scrollToBottom()
  }
  //监听当前交谈对象是否变化，重新初始化页面
  watch(
    () => [props.user],
    async () => {
      // 同步当前浏览对象（用于桌面通知判断）
      websocketStore.setCurrentViewingUid(props.user?.uid || null)

      if (props.user?.uid) {
        isLoadingMessage.value = true
        // 重置分页状态
        hasMoreOlder.value = true
        hasMoreNewer.value = false
        isLoadingOlder.value = false
        isLoadingNewer.value = false
        hasTriedLoadOlder.value = false
        // 取得消息列表（默认加载最新20条，后端返回DESC需要反转）
        try {
          const result = await messageService.getLoginUserMessages({
            uid: props.user.uid,
            type: props.user.type,
            forward: false,
            limit: PAGE_SIZE,
          })
          // 后端 forward=false 时 ORDER BY c_id DESC，反转后按时间正序显示
          messages.value = result.reverse()
          replaceAll(messages.value)
          if (messages.value.length < PAGE_SIZE) {
            hasMoreOlder.value = false
          }
          isLoadingMessage.value = false
          scrollToBottom(false)
          // 如果是群组，加载成员统计和群公告
          if (isGroup.value) {
            loadUserStatus()
            loadUnreadAnnouncements()
          }

          // 进入聊天时发送已读回执
          if (loginUser.value) {
            sendReadReceiptDebounced(getLastPersistedMessageId())
          }
        } catch (error: any) {
          showToastError(error, '加载消息失败')
          isLoadingMessage.value = false
        }
      }
    },
    {
      immediate: true,
    }
  )
  // 处理收到的 WebSocket 消息
  const handleReceivedMessage = (message: Message) => {
    if (message.status === MessageStatus.RECALLED) {
      // 关闭可能正在展示的右键菜单，防止对方正在右键菜单时撤回后遗留白色浮层
      contextMenu.value.show = false
      const existingMessage = messages.value.find((m: Message) => m.id === message.id)
      if (existingMessage) {
        existingMessage.status = MessageStatus.RECALLED
        updateMessage(existingMessage)
      }
      return
    }

    // 判断是否是当前聊天相关的消息
    const isRelevantMessage =
      // 单聊：对方→我
      (props.user &&
        message.from.uid === props.user.uid &&
        message.to.uid === loginUser.value?.uid) ||
      // 单聊/群聊：我→对方
      (message.from.uid === loginUser.value?.uid && message.to.uid === props.user?.uid) ||
      // 群聊：群成员→群
      (isGroup.value && message.to.uid === props.user?.uid)

    if (isRelevantMessage) {
      // 检查消息是否已存在（避免重复添加）
      const existingMessage = messages.value.find((m) => m.uid === message.uid)
      if (existingMessage) {
        // 更新消息ID和时间戳（服务器回执）
        existingMessage.id = message.id
        existingMessage.timestamp = message.timestamp
        existingMessage.sendStatus = SendStatus.SEND_SUCCESS
        // 增量更新 displayItems 中对应项
        updateMessage(existingMessage)
      } else {
        messages.value.push(message)
        appendMessage(message)
        // 自动滚动到底部
        scrollToBottom()
        // 收到对方消息时自动发送已读回执
        if (message.from.uid !== loginUser.value?.uid && loginUser.value) {
          sendReadReceiptDebounced(message.id > 0 ? message.id : undefined)
        }
      }
    }
  }

  // 处理 WebSocket 事件（撤回失败等）
  const handleEventMessage = (event: any) => {
    if (event.eventType === EventTypeEnum.RECALL_FAILED) {
      showToastError(new Error('撤回失败'), '撤回失败')
    }
  }

  // 监听消息容器高度变化（输入框增高时容器缩小，保持在底部）
  let resizeObserver: ResizeObserver | null = null

  // 组件挂载后恢复滚动位置或滚动到底部，并订阅消息
  onMounted(() => {
    // 订阅 WebSocket 消息
    unsubscribeMessage = websocketStore.subscribeMessage(handleReceivedMessage)
    // 订阅 WebSocket 事件（撤回失败等错误通知）
    unsubscribeEvent = websocketStore.subscribeEvent(handleEventMessage)
    document.addEventListener('keydown', handleContextMenuKeydown)
    document.addEventListener('wheel', handleGlobalWheel, { passive: true })

    // 监听消息容器高度变化：输入框增高 → 容器缩小 → 若用户在底部则自动滚到底部
    nextTick(() => {
      const container = messageListContainerRef.value?.$el as HTMLDivElement
      if (container) {
        resizeObserver = new ResizeObserver(() => {
          if (isUserNearBottom.value) {
            scrollToBottom(false)
          }
        })
        resizeObserver.observe(container)
      }
    })
  })
  onUnmounted(() => {
    // 清理键盘事件监听
    document.removeEventListener('keydown', handleContextMenuKeydown)
    document.removeEventListener('wheel', handleGlobalWheel)
    // 组件卸载时取消订阅
    if (unsubscribeMessage) {
      unsubscribeMessage()
      unsubscribeMessage = null
    }
    if (unsubscribeEvent) {
      unsubscribeEvent()
      unsubscribeEvent = null
    }
    // 清理防抖定时器
    if (readReceiptTimer) {
      clearTimeout(readReceiptTimer)
      readReceiptTimer = null
    }
    // 清理 ResizeObserver
    if (resizeObserver) {
      resizeObserver.disconnect()
      resizeObserver = null
    }
  })
  // 获取有效的锚点ID（跳过尚未持久化的消息，id=0）
  const getOldestMessageId = (): number | null => {
    for (const m of messages.value) {
      if (m.id > 0) return m.id
    }
    return null
  }
  const getNewestMessageId = (): number | null => {
    for (let i = messages.value.length - 1; i >= 0; i--) {
      if (messages.value[i].id > 0) return messages.value[i].id
    }
    return null
  }
  // 加载更早的消息（向前滚动）
  const loadOlderMessages = async () => {
    if (isLoadingOlder.value || !hasMoreOlder.value || !props.user) return
    hasTriedLoadOlder.value = true
    const anchorId = getOldestMessageId()
    isLoadingOlder.value = true
    try {
      const olderMessages = await messageService.getLoginUserMessages({
        uid: props.user.uid,
        type: props.user.type,
        anchorId: anchorId,
        forward: false,
        limit: PAGE_SIZE,
      })
      if (olderMessages.length < PAGE_SIZE) {
        hasMoreOlder.value = false
      }
      if (olderMessages.length > 0) {
        // 保存当前滚动高度，用于恢复滚动位置
        const container = messageListContainerRef.value?.$el as HTMLDivElement
        const prevScrollHeight = container?.scrollHeight || 0
        // 后端返回 DESC 顺序（最新在前），反转后按时间正序插入头部
        const ascending = olderMessages.reverse()
        messages.value = [...ascending, ...messages.value]
        prependMessages(ascending)
        // 恢复滚动位置，避免页面跳动
        await nextTick()
        if (container) {
          container.scrollTop = container.scrollHeight - prevScrollHeight
        }
      }
    } catch (error: any) {
      showToastError(error, '加载更早消息失败')
    } finally {
      isLoadingOlder.value = false
    }
  }
  // 加载更新的消息（向后滚动）
  const loadNewerMessages = async () => {
    if (isLoadingNewer.value || !hasMoreNewer.value || !props.user) return
    const anchorId = getNewestMessageId()
    if (!anchorId) return
    isLoadingNewer.value = true
    try {
      const newerMessages = await messageService.getLoginUserMessages({
        uid: props.user.uid,
        type: props.user.type,
        anchorId: anchorId,
        forward: true,
        limit: PAGE_SIZE,
      })
      if (newerMessages.length < PAGE_SIZE) {
        hasMoreNewer.value = false
      }
      if (newerMessages.length > 0) {
        // 后端返回 ASC 顺序（最旧在前），直接追加到列表尾部
        messages.value = [...messages.value, ...newerMessages]
        appendMessages(newerMessages)
        await nextTick()
      }
    } catch (error: any) {
      showToastError(error, '加载更新消息失败')
    } finally {
      isLoadingNewer.value = false
    }
  }
  // 滚动事件处理
  let scrollTimer: ReturnType<typeof setTimeout> | null = null
  const isUserNearBottom = ref(true)
  const handleScroll = () => {
    if (scrollTimer) return
    scrollTimer = setTimeout(() => {
      scrollTimer = null
      const container = messageListContainerRef.value?.$el as HTMLDivElement
      if (!container) return
      const threshold = 50 // 距离边缘的阈值（px）
      // 记录用户是否在底部附近（用于输入框高度变化时判断是否需要自动滚动）
      isUserNearBottom.value =
        container.scrollTop + container.clientHeight >= container.scrollHeight - threshold
      // 滚动到顶部附近 → 加载更早的消息
      if (container.scrollTop <= threshold) {
        loadOlderMessages()
      }
      // 滚动到底部附近 → 加载更新的消息
      if (isUserNearBottom.value) {
        loadNewerMessages()
      }
    }, 350) // 350ms 防抖
  }
  // 滚动到底部
  const scrollToBottom = (animate: boolean = true) => {
    nextTick(() => {
      if (messageListContainerRef.value) {
        // 直接操作v-list元素，它的父容器v-card-text才是真正的滚动容器
        const scrollContainer: HTMLDivElement = messageListContainerRef.value.$el
        if (scrollContainer) {
          scrollContainer.scrollTo({
            top: scrollContainer.scrollHeight,
            behavior: animate ? 'smooth' : 'auto',
          })
        }
      }
    })
  }
</script>
<style scoped>
  .message-context-menu-anchor {
    position: fixed;
    width: 0;
    height: 0;
    z-index: 3000;
    pointer-events: none;
  }
  .message-context-menu-anchor :deep(.v-overlay__content) {
    pointer-events: auto;
  }
  .message-hover-actions {
    opacity: 0;
    transition: opacity 0.2s ease;
  }
  .message-row:hover .message-hover-actions {
    opacity: 1;
  }
  .message-text {
    white-space: pre-wrap;
    word-break: break-word;
  }
  .message-link {
    color: #1976d2;
    text-decoration: underline;
    cursor: pointer;
  }
  .message-link:hover {
    color: #1565c0;
  }
  .message-card {
    border-radius: 12px;
  }
  .message-sent {
    background-color: #e3fded;
    max-width: 75%;
  }
  .message-received {
    background-color: #f5f5f5;
  }
  .received-bubble-wrapper {
    display: flex;
    flex-direction: column;
    max-width: 75%;
  }
  .rotating {
    animation: rotate 1.5s linear infinite;
  }
  @keyframes rotate {
    from {
      transform: rotate(0deg);
    }
    to {
      transform: rotate(360deg);
    }
  }
  .date-separator-text {
    font-size: 12px;
    color: #999;
    background-color: #f0f0f0;
    padding: 4px 12px;
    border-radius: 4px;
  }
  .loading-indicator-text {
    font-style: italic;
    color: #bbb;
    font-size: 12px;
    user-select: none;
  }

  .drag-overlay {
    position: absolute;
    top: 0;
    left: 0;
    right: 0;
    bottom: 0;
    background: rgba(0, 0, 0, 0.35);
    z-index: 20;
    border: 3px dashed rgba(255, 255, 255, 0.5);
    border-radius: 0;
    pointer-events: none;
    backdrop-filter: blur(1px);
    color: #fff;
    letter-spacing: 0.5px;
  }

  .position-relative {
    position: relative;
  }

  .recalled-card {
    opacity: 0.65;
    border-radius: 8px;
    border: 1px dashed #ccc !important;
    background-color: #f5f5f5 !important;
  }

  .recalled-reedit-link {
    color: #4a7cff;
    cursor: pointer;
    margin-left: 8px;
  }

  .recalled-reedit-link:hover {
    color: #2a5ce0;
    text-decoration: underline;
  }

  .recall-context-menu {
    background: #ffffff;
    border: 1px solid #e0e0e0;
    border-radius: 6px;
    padding: 4px 0;
    box-shadow: 0 2px 8px rgba(0, 0, 0, 0.12);
    min-width: 160px;
  }

  .recall-menu-item {
    display: flex;
    align-items: center;
    gap: 8px;
    padding: 4px 12px;
    cursor: pointer;
    user-select: none;
  }

  .recall-menu-item:hover {
    background: #f0f0f0;
  }

  .recall-menu-icon {
    color: #555;
    flex-shrink: 0;
  }

  .recall-menu-label {
    font-size: 13px;
    color: #333;
    flex: 1;
  }

  .recall-menu-shortcut {
    font-size: 12px;
    color: #999;
    margin-left: 24px;
    flex-shrink: 0;
  }
</style>
