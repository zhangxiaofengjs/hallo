<template>
  <v-container
      fluid
      class="h-100 pa-0 d-flex flex-column position-relative"
      @dragover="handleDragOver"
      @dragleave="handleDragLeave"
      @drop="handleDrop"
    >
    <!-- 拖拽区域提示 -->
    <div
      v-if="isDragover"
      class="drag-overlay d-flex flex-column justify-center align-center"
    >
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
            <template v-if="isGroup">
              [在线]{{ userOnlineCount }}/{{ userTotalCount }}
            </template>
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
        <v-btn icon="mdi-web" variant="text" />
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
        <div class="d-flex justify-center align-center" style="min-height: 36px;">
          <span v-show="isLoadingOlder" class="loading-indicator-text">消息加载中...</span>
          <span v-show="!hasMoreOlder && hasTriedLoadOlder && !isLoadingOlder" class="loading-indicator-text">消息已到顶部</span>
        </div>
        <v-list class="pa-0">
          <template v-for="item in displayItems" :key="item.key">
            <!-- 日期分割线 -->
            <div
              v-if="item.type === 'date-separator'"
              class="d-flex align-center justify-center py-3"
            >
              <span class="date-separator-text">
                {{ formatDate(item.date, 'yyyy年MM月dd日') }}
              </span>
            </div>
            <!-- 消息项 -->
            <v-list-item v-else class="pl-2 pr-2 pt-1 pb-1">
              <!-- 自己发送的消息（右对齐） -->
              <div
                v-if="item.message.from.uid === loginUser?.uid"
                class="d-flex align-start justify-end message-row"
              >
                <div class="d-flex flex-column align-end flex-grow-1">
                  <v-card flat class="message-card message-sent">
                    <v-card-text class="pt-1 pl-3 pr-3 pb-1">
                      <!-- TEXT 消息 -->
                      <div v-if="item.message.messageType === MessageType.TEXT" class="text-body-2">
                        {{ item.message.content }}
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
                      <div class="d-flex justify-end align-center mt-1">
                        <span class="text-caption text-grey">{{ item.message.timestamp }}</span>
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
                    </v-card-text>
                  </v-card>
                  <div class="message-hover-actions pt-1">
                    <v-btn
                      class="icon-hover-gold"
                      icon="mdi-share"
                      density="compact"
                      variant="plain"
                      color="grey-lighten-1"
                    />
                    <v-btn
                      class="icon-hover-gold"
                      icon="mdi-emoticon-plus"
                      density="compact"
                      size="small"
                      variant="plain"
                      color="grey-lighten-1"
                      @click="showEmojiPicker = true"
                    />
                  </div>
                </div>
                <div class="pl-2">
                  <v-avatar
                    :color="toolService.getAvatarColor(item.message.from.uid)"
                    :text="item.message.from.nickname?.substring(0, 1) || ''"
                    :image="loginUser?.avatar"
                    size="36"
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
                    :image="item.message.from.avatar"
                    size="36"
                    class="text-h6"
                  ></v-avatar>
                </div>
                <div class="d-flex flex-column align-start flex-grow-1">
                  <div class="received-bubble-wrapper">
                    <v-card flat class="message-card message-received">
                      <v-card-text class="pt-1 pl-3 pr-3 pb-1">
                        <!-- TEXT 消息 -->
                        <div v-if="item.message.messageType === MessageType.TEXT" class="text-body-2">
                          {{ item.message.content }}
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
                        <div class="d-flex justify-end mt-1">
                          <span class="text-caption text-grey">{{ item.message.timestamp }}</span>
                        </div>
                      </v-card-text>
                    </v-card>
                    <div class="message-hover-actions pt-1 align-self-end">
                      <v-btn
                        class="icon-hover-gold"
                        icon="mdi-share"
                        density="compact"
                        variant="plain"
                        color="grey-lighten-1"
                      />
                      <v-btn
                        class="icon-hover-gold"
                        icon="mdi-emoticon-plus"
                        density="compact"
                        size="small"
                        variant="plain"
                        color="grey-lighten-1"
                        @click="showEmojiPicker = true"
                      />
                    </div>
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
      <v-divider></v-divider>
      <!-- 消息输入区 -->
      <v-sheet color="grey-lighten-4">
        <!-- 待发送文件预览 -->
        <PendingFilePreview
          :files="pendingFiles"
          @remove="removePendingFile"
        />
        <v-card-actions class="flex-grow-0 flex-shrink-0">
          <v-btn
            class="icon-hover-gold"
            icon="mdi-emoticon-plus"
            density="compact"
            color="primary"
            @click="showEmojiPicker = true"
          />
          <v-btn
            class="icon-hover-gold"
            icon="mdi-paperclip"
            density="compact"
            color="primary"
            @click="triggerFileInput"
          />
          <input
            ref="fileInputRef"
            type="file"
            style="display: none"
            @change="handleFileSelected"
          />
          <div class="d-flex align-center w-100">
            <v-text-field
              ref="messageTextField"
              v-model="messageInput"
              bg-color="white"
              placeholder="输入消息"
              variant="outlined"
              density="compact"
              hide-details
              class="flex-grow-1"
              @keyup.enter="sendMessage"
              @paste="handlePaste"
            />
            <v-btn :icon="'mdi-send'" color="primary" class="ml-0" @click="sendMessage" />
          </div>
        </v-card-actions>
        <v-progress-linear
          v-if="uploading"
          v-model="uploadProgress"
          color="primary"
          height="3"
        />
      </v-sheet>
    </v-card>
  </v-container>
  <image-lightbox
    v-model="showLightbox"
    :images="lightboxImages"
    :initial-index="lightboxIndex"
  />
  <h-msg-dialog ref="msgDlgRef"></h-msg-dialog>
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
  <GroupAnnouncementCreateDialog
    v-model="showCreateDialog"
    @confirm="handleCreateAnnouncement"
  />
  <!-- 已读状态明细弹窗 -->
  <GroupAnnouncementReadStatusDialog
    v-model="showReadStatusDialog"
    :group-uid="props.user?.uid || ''"
    :announcement-id="readStatusAnnouncementId"
  />
</template>
<script lang="ts" setup>
  import '@styles/common.less'
  import { ref, watch, onMounted, onUnmounted, computed, nextTick } from 'vue'
  import { useRouter } from 'vue-router'
  import { type User } from '@/types/user'
  import { UserEnum, UserStatusEnum } from '@/enums/userEnum'
  import i8nService from '@/utils/i8nUtil'
  import errorService from '@/utils/logUtil'
  import messageService from '@/services/messageService'
  import groupService from '@/services/groupService'
  import { type FileAttachment, type Message } from '@/types/message'
  import { MessageType, SendStatus } from '@/enums/messageEnum'
  import toolService from '@/utils/toolUtil'
  import { storeToRefs } from 'pinia'
  import { useLoginUserStore } from '@/stores/loginUserStore'
  import { useWebSocketStore } from '@/stores/websocketStore'
  import { type VCardText } from 'vuetify/components'
  import HMsgDialog from '@/components/MsgDialogComponent.vue'
  import EmojiPicker from '@/components/EmojiPickerComponent.vue'
  import ContactOverviewDialog from '@/components/ContactOverviewDialog.vue'
  import ImageLightbox from '@/components/ImageLightbox.vue'
  import GroupAnnouncementBanner from '@/views/chat/components/group/AnnouncementBanner.vue'
  import GroupAnnouncementListDialog from '@/views/chat/components/group/AnnouncementListDialog.vue'
  import GroupAnnouncementDetailDialog from '@/views/chat/components/group/AnnouncementDetailDialog.vue'
  import GroupAnnouncementReadStatusDialog from '@/views/chat/components/group/AnnouncementReadStatusDialog.vue'
  import GroupAnnouncementCreateDialog from '@/views/chat/components/group/AnnouncementCreateDialog.vue'
  import GroupUsersDialog from '@/views/chat/components/group/UsersDialog.vue'
  import { formatDate, today } from '@/utils/dateUtil'
  import { useUsers as useGroupUsers } from '@/views/chat/composables/group/useUsers'
  import { useAnnouncements as useGroupAnnouncements } from '@/views/chat/composables/group/useAnnouncements'
  import { useFileUpload, resolveAttachment } from '@/views/chat/composables/file/useFileUpload'
  import MessageImageBubble from '@/views/chat/components/file/MessageImageBubble.vue'
  import MessageFileCard from '@/views/chat/components/file/MessageFileCard.vue'
  import PendingFilePreview from '@/views/chat/components/file/PendingFilePreview.vue'
  const props = defineProps<{
    user: User | undefined
  }>()
  const loginUserStore = useLoginUserStore()
  const { user: loginUser } = storeToRefs(loginUserStore)
  const websocketStore = useWebSocketStore()
  const msgDlgRef = ref<InstanceType<typeof HMsgDialog>>()
  const messageTextField = ref<any>()

  // 文件上传（composable）
  const {
    fileInputRef,
    pendingFiles,
    uploading,
    uploadProgress,
    isDragover,
    triggerFileInput,
    removePendingFile,
    handleFileSelected,
    handlePaste,
    handleDragOver,
    handleDragLeave,
    handleDrop,
    uploadSingleFile,
    removeProcessedFiles,
  } = useFileUpload(
    () => props.user,
    () => loginUser.value,
    {
      focusInput: () => {
        const inputEl = (messageTextField.value?.$el as HTMLElement)?.querySelector('input') as HTMLInputElement
        inputEl?.focus()
      },
    },
  )
  const isGroup = computed(() => props.user?.type === UserEnum.GROUP)
  // 表情选择器显示状态
  const showEmojiPicker = ref(false)
  // 选中表情后插入到输入框
  const handleEmojiSelect = (emoji: string) => {
    const current = messageInput.value || ''
    messageInput.value = current + emoji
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
    showError: (error: any) => msgDlgRef.value?.showError(error),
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
      msgDlgRef.value?.showError(error)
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
    showError: (error: any) => msgDlgRef.value?.showError(error),
  })
  // 当前的消息列表
  const messages = ref<Message[]>([])
  // 日期分割线类型
  type DateSeparatorItem = { type: 'date-separator'; date: string; key: string }
  type MessageItem = { type: 'message'; message: Message; key: string; attachment: FileAttachment | null }
  type DisplayItem = DateSeparatorItem | MessageItem
  // 带日期分割线的消息列表
  const displayItems = computed<DisplayItem[]>(() => {
    const items: DisplayItem[] = []
    let lastDate = ''
    for (const message of messages.value) {
      const date = message.timestamp?.substring(0, 10) // 'YYYY-MM-DD'
      if (date && date !== lastDate) {
        items.push({ type: 'date-separator', date, key: `date-${date}` })
        lastDate = date
      }
      const isMedia =
        message.messageType === MessageType.IMAGE ||
        message.messageType === MessageType.FILE
      items.push({
        type: 'message',
        message,
        key: `msg-${message.uid || message.id}`,
        attachment: isMedia ? resolveAttachment(message) : null,
      })
    }
    return items
  })

  const showLightbox = ref(false)
  const lightboxImages = ref<Message[]>([])
  const lightboxIndex = ref(0)

  // 打开灯箱
  const openLightbox = (message: Message) => {
    const allImages = messages.value.filter(
      (m) => m.messageType === MessageType.IMAGE
    )
    // 优先按 uid 匹配（需 uid 存在，避免 undefined === undefined 误匹配到第一条）；
    // uid 不存在时兜底按 id 匹配（仅 id > 0 的已持久化消息）
    const currentIndex = allImages.findIndex(
      (m) =>
        (message.uid && m.uid === message.uid) ||
        (message.id > 0 && m.id === message.id),
    )
    lightboxImages.value = allImages
    lightboxIndex.value = currentIndex >= 0 ? currentIndex : 0
    showLightbox.value = true
  }

  // 取消订阅函数
  let unsubscribeMessage: (() => void) | null = null
  // 防抖的已读回执，300ms 内的多次调用合并为一次
  let readReceiptTimer: ReturnType<typeof setTimeout> | null = null
  const sendReadReceiptDebounced = (lastReadMessageId?: number) => {
    if (!props.user?.uid || !loginUser.value) return
    const targetType = isGroup.value ? 'group' : 'user'
    if (readReceiptTimer) clearTimeout(readReceiptTimer)
    readReceiptTimer = setTimeout(() => {
      websocketStore.sendReadReceipt(props.user!.uid, loginUser.value!.uid, targetType, lastReadMessageId)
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
  // 上一次浏览的聊天UID（用于通知服务端离开/进入）
  let previousUserUid: string | null = null
  // 是否正在加载消息
  const isLoadingMessage = ref<boolean>(false)
  // 分页相关状态
  const PAGE_SIZE = 10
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
      return props.user?.uid ? (messageInputs.value[props.user?.uid] || '') : ''
    },
    set: (value: string) => {
      if (props.user?.uid) {
        messageInputs.value[props.user?.uid] = value
      }
    },
  })
  // 为每个联系人维护独立的输入框状态
  const messageInputs = ref<Record<string, string>>({})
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
        errorService.error(new Error('文件上传失败，请重试'))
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
          timestamp: today('yyyy-MM-dd HH:mm:ss'),
          sendStatus: SendStatus.SENDING,
        }
        messages.value.push(textMessage)
        await websocketStore.sendMessage(textMessage)
      } catch (error) {
        errorService.error(error)
      }
    }

    messageInput.value = ''
    scrollToBottom()
  }
  //监听当前交谈对象是否变化，重新初始化页面
  watch(
    () => [props.user],
    async () => {
      // 离开上一个聊天界面
      if (previousUserUid && previousUserUid !== props.user?.uid) {
        websocketStore.sendViewNotification(previousUserUid, 'leave')
      }

      if (props.user?.uid) {
        isLoadingMessage.value = true
        // 重置分页状态
        hasMoreOlder.value = true
        hasMoreNewer.value = false
        isLoadingOlder.value = false
        isLoadingNewer.value = false
        hasTriedLoadOlder.value = false
        // 取得消息列表（默认加载最新10条，后端返回DESC需要反转）
        try {
          const result = await messageService.getLoginUserMessages({
            uid: props.user.uid,
            type: props.user.type,
            forward: false,
            limit: PAGE_SIZE,
          })
          // 后端 forward=false 时 ORDER BY c_id DESC，反转后按时间正序显示
          messages.value = result.reverse()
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

          // 通知服务端进入新聊天界面
          if (previousUserUid !== props.user.uid) {
            websocketStore.sendViewNotification(props.user.uid, 'enter')
            previousUserUid = props.user.uid
          }
        } catch (error: any) {
          msgDlgRef.value?.showError(error)
          isLoadingMessage.value = false
        }
      } else {
        previousUserUid = null
      }
    },
    {
      immediate: true,
    }
  )
  // 处理收到的 WebSocket 消息
  const handleReceivedMessage = (message: Message) => {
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
        // 更新消息ID和时间戳
        existingMessage.id = message.id
        existingMessage.timestamp = message.timestamp
        existingMessage.sendStatus = SendStatus.SEND_SUCCESS
      } else {
        messages.value.push(message)
        // 自动滚动到底部
        scrollToBottom()
        // 收到对方消息时自动发送已读回执
        if (message.from.uid !== loginUser.value?.uid && loginUser.value) {
          sendReadReceiptDebounced(message.id > 0 ? message.id : undefined)
        }
      }
    }
  }
  // 组件挂载后恢复滚动位置或滚动到底部，并订阅消息
  onMounted(() => {
    // 订阅 WebSocket 消息
    unsubscribeMessage = websocketStore.subscribeMessage(handleReceivedMessage)
  })
  onUnmounted(() => {
    // 通知服务端离开当前聊天界面
    if (previousUserUid) {
      websocketStore.sendViewNotification(previousUserUid, 'leave')
      previousUserUid = null
    }
    // 组件卸载时取消订阅
    if (unsubscribeMessage) {
      unsubscribeMessage()
      unsubscribeMessage = null
    }
    // 清理防抖定时器
    if (readReceiptTimer) {
      clearTimeout(readReceiptTimer)
      readReceiptTimer = null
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
        // 后端返回 DESC 顺序（最新在前），需要反转后插入到列表头部
        messages.value = [...olderMessages.reverse(), ...messages.value]
        // 恢复滚动位置，避免页面跳动
        await nextTick()
        if (container) {
          container.scrollTop = container.scrollHeight - prevScrollHeight
        }
      }
    } catch (error: any) {
      msgDlgRef.value?.showError(error)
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
        await nextTick()
      }
    } catch (error: any) {
      msgDlgRef.value?.showError(error)
    } finally {
      isLoadingNewer.value = false
    }
  }
  // 滚动事件处理
  let scrollTimer: ReturnType<typeof setTimeout> | null = null
  const handleScroll = () => {
    if (scrollTimer) return
    scrollTimer = setTimeout(() => {
      scrollTimer = null
      const container = messageListContainerRef.value?.$el as HTMLDivElement
      if (!container) return
      const threshold = 50 // 距离边缘的阈值（px）
      // 滚动到顶部附近 → 加载更早的消息
      if (container.scrollTop <= threshold) {
        loadOlderMessages()
      }
      // 滚动到底部附近 → 加载更新的消息
      if (container.scrollTop + container.clientHeight >= container.scrollHeight - threshold) {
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
  .message-hover-actions {
    opacity: 0;
    transition: opacity 0.2s ease;
  }
  .message-row:hover .message-hover-actions {
    opacity: 1;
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
</style>
