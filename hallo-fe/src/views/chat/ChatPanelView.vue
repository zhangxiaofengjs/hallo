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
      <v-card-title class="chat-header-bar pa-2 d-flex align-center flex-grow-0 flex-shrink-0">
        <v-icon
          :icon="isGroup ? 'mdi-account-group' : 'mdi-account'"
          color="primary"
          size="22"
          class="mr-2"
        />
        <div class="flex-grow-1 d-flex align-baseline gap-2 chat-header-title-wrap">
          <div class="chat-header-name">{{ props.user?.nickname }}</div>
          <div
            v-if="props.user?.status !== undefined"
            class="text-caption text-medium-emphasis text-left chat-header-status"
          >
            <template v-if="isGroup">
              <span
                class="chat-header-count"
                :title="`在线：${userOnlineCount}人 / 总人数：${userTotalCount}人`"
              >
                {{ userOnlineCount }} / {{ userTotalCount }}
              </span>
            </template>
          </div>
        </div>
        <div v-if="isGroup" class="d-flex chat-header-actions">
          <v-btn
            icon="mdi-account-group"
            color="primary"
            variant="text"
            title="群成员管理"
            @click="openUsersDialog"
          />
          <v-btn
            icon="mdi-bullhorn"
            color="primary"
            variant="text"
            title="群公告"
            @click="openAnnouncementListDialog"
          />
        </div>
      </v-card-title>
      <v-divider></v-divider>
      <!-- 群公告横幅 -->
      <GroupAnnouncementBanner
        v-if="isGroup"
        :items="displayUnreadAnnouncements"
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
              <!-- 系统通知 -->
              <div v-if="getNoticeContent(item.message)" class="d-flex justify-center py-2">
                <span class="notice-text">{{ getNoticeContent(item.message) }}</span>
              </div>
              <!-- 已撤回的消息 -->
              <div
                v-else-if="item.message.status === MessageStatus.RECALLED"
                class="d-flex flex-column align-center"
              >
                <v-card
                  flat
                  class="recalled-card"
                  style="max-width: fit-content"
                  @contextmenu.prevent="openMessageContextMenu($event, item.message)"
                >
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
                <div
                  v-if="(item.message.replyCount ?? 0) > 0"
                  class="thread-count-row"
                  @click="openThreadPanel(item.message)"
                >
                  <div class="thread-count-avatars">
                    <v-avatar
                      v-for="(p, i) in (item.message.threadParticipants ?? []).slice(0, 3)"
                      :key="p.uid"
                      :color="toolService.getAvatarColor(p.uid)"
                      :text="p.nickname?.substring(0, 1) || ''"
                      :image="resolveAvatarUrl(p.avatar)"
                      size="20"
                      class="thread-count-avatar"
                      :style="{ marginLeft: i > 0 ? '-8px' : '0' }"
                    />
                  </div>
                  <span class="thread-count-text">{{ item.message.replyCount }} 条回复</span>
                </div>
              </div>
              <!-- 自己发送的消息（右对齐） -->
              <div
                v-else-if="item.message.from.uid === loginUser?.uid"
                class="d-flex align-start justify-end message-row"
              >
                <div class="d-flex flex-column align-end flex-grow-1 message-col">
                  <!-- 公告消息（可点击） -->
                  <v-card
                    v-if="getAnnouncementSystemSegment(item.message)"
                    flat
                    class="message-card message-sent h-scrollbar"
                    :class="announcementCardClass(item.message)"
                    @click="handleSystemAnnouncementClick(item.message)"
                    @contextmenu.prevent
                    :ripple="false"
                  >
                    <v-card-text class="pt-2 pl-3 pr-3 pb-2">
                      <GroupAnnouncementMessageCard
                        :key="`ann-${item.message.uid || item.message.id}-${getAnnouncementSystemSegment(item.message)?.deleted ?? 0}`"
                        :message="item.message"
                      />
                    </v-card-text>
                  </v-card>
                  <!-- 普通消息 -->
                  <v-card
                    v-else
                    flat
                    class="message-card message-sent h-scrollbar"
                    @contextmenu.prevent="openMessageContextMenu($event, item.message)"
                  >
                    <v-card-text class="pt-2 pl-3 pr-3 pb-2">
                      <MessageSegmentRenderer
                        :segments="item.message.content ?? []"
                        :member-name-map="memberNameMap"
                        @lightbox="
                          (fileUid: string) => openLightboxBySegment(item.message, fileUid)
                        "
                        @image-loaded="handleImageLoaded"
                      >
                        <template v-if="item.message.sendStatus !== undefined" #trailing>
                          <v-icon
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
                          />
                        </template>
                      </MessageSegmentRenderer>
                    </v-card-text>
                  </v-card>
                  <div
                    v-if="(item.message.replyCount ?? 0) > 0"
                    class="thread-count-row"
                    @click="openThreadPanel(item.message)"
                  >
                    <div class="thread-count-avatars">
                      <v-avatar
                        v-for="(p, i) in (item.message.threadParticipants ?? []).slice(0, 3)"
                        :key="p.uid"
                        :color="toolService.getAvatarColor(p.uid)"
                        :text="p.nickname?.substring(0, 1) || ''"
                        :image="resolveAvatarUrl(p.avatar)"
                        size="20"
                        class="thread-count-avatar"
                        :style="{ marginLeft: i > 0 ? '-8px' : '0' }"
                      />
                    </div>
                    <span class="thread-count-text">{{ item.message.replyCount }} 条回复</span>
                  </div>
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
                <div class="d-flex flex-column align-start flex-grow-1 message-col">
                  <!-- 群聊：对方名字左对齐（分组第一条消息） -->
                  <div v-if="isGroup" class="text-caption text-grey mb-1 mt-n1">
                    {{ item.message.from.nickname }}
                  </div>
                  <!-- 公告消息（可点击） -->
                  <v-card
                    v-if="getAnnouncementSystemSegment(item.message)"
                    flat
                    class="message-card message-received h-scrollbar"
                    :class="announcementCardClass(item.message)"
                    @click="handleSystemAnnouncementClick(item.message)"
                    @contextmenu.prevent
                    :ripple="false"
                  >
                    <v-card-text class="pt-2 pl-3 pr-3 pb-2">
                      <GroupAnnouncementMessageCard
                        :key="`ann-${item.message.uid || item.message.id}-${getAnnouncementSystemSegment(item.message)?.deleted ?? 0}`"
                        :message="item.message"
                      />
                    </v-card-text>
                  </v-card>
                  <!-- 普通消息 -->
                  <v-card
                    v-else
                    flat
                    class="message-card message-received h-scrollbar"
                    @contextmenu.prevent="openMessageContextMenu($event, item.message)"
                  >
                    <v-card-text class="pt-2 pl-3 pr-3 pb-2">
                      <MessageSegmentRenderer
                        :segments="item.message.content ?? []"
                        :member-name-map="memberNameMap"
                        @lightbox="
                          (fileUid: string) => openLightboxBySegment(item.message, fileUid)
                        "
                        @image-loaded="handleImageLoaded"
                      />
                    </v-card-text>
                  </v-card>
                  <div
                    v-if="(item.message.replyCount ?? 0) > 0"
                    class="thread-count-row"
                    @click="openThreadPanel(item.message)"
                  >
                    <div class="thread-count-avatars">
                      <v-avatar
                        v-for="(p, i) in (item.message.threadParticipants ?? []).slice(0, 3)"
                        :key="p.uid"
                        :color="toolService.getAvatarColor(p.uid)"
                        :text="p.nickname?.substring(0, 1) || ''"
                        :image="resolveAvatarUrl(p.avatar)"
                        size="20"
                        class="thread-count-avatar"
                        :style="{ marginLeft: i > 0 ? '-8px' : '0' }"
                      />
                    </div>
                    <span class="thread-count-text">{{ item.message.replyCount }} 条回复</span>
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
        :mention-users="isGroup ? groupUsers : []"
        :chat-type="props.user?.type!"
        @send="sendMessage"
        @file-add="addPendingFiles"
        @file-remove="removePendingFile"
        @start-voice-call="handleStartVoiceCall"
        @start-screen-share="handleStartScreenShare"
      />
    </v-card>
  </v-container>
  <image-lightbox
    v-model="showLightbox"
    :images="lightboxImages"
    :initial-index="lightboxIndex"
    @edit="openEditorFromLightbox"
  />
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
          v-if="contextMenu.message && canReplyMessage(contextMenu.message)"
          class="recall-menu-item"
          @click="handleContextReply"
        >
          <v-icon icon="mdi-message-reply-text-outline" size="15" class="recall-menu-icon" />
          <span class="recall-menu-label">回复</span>
        </div>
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
  import ImageLightbox, { type LightboxImage } from '@/components/ImageLightbox.vue'
  import { useToast } from '@/composables/useToast'
  import { EventTypeEnum } from '@/enums/eventTypeEnum'
  import { MessageSegmentType, MessageStatus, SendStatus } from '@/enums/messageEnum'
  import { UserEnum, UserStatusEnum } from '@/enums/userEnum'
  import groupService from '@/services/groupService'
  import messageService from '@/services/messageService'
  import { useLoginUserStore } from '@/stores/loginUserStore'
  import { useScreenShareStore } from '@/stores/screenShareStore'
  import { useSecondaryPanelStore } from '@/stores/secondaryPanelStore'
  import { useVoiceCallStore } from '@/stores/voiceCallStore'
  import { useWebSocketStore } from '@/stores/websocketStore'
  import type { AnnouncementSegment, ImageSegment, MessageSegment } from '@/types/message'
  import { type Message } from '@/types/message'
  import { type User } from '@/types/user'
  import { resolveAvatarUrl } from '@/utils/avatarUtil'
  import { convertMentionsToText, trimBoundaryWhitespace } from '@/utils/mentionUtil'
  import toolService from '@/utils/toolUtil'
  import ChatInputArea from '@/views/chat/components/ChatInputArea.vue'
  import MessageSegmentRenderer from '@/views/chat/components/MessageSegmentRenderer.vue'
  import GroupAnnouncementBanner from '@/views/chat/components/group/AnnouncementBanner.vue'
  import GroupAnnouncementCreateDialog from '@/views/chat/components/group/AnnouncementCreateDialog.vue'
  import GroupAnnouncementDetailDialog from '@/views/chat/components/group/AnnouncementDetailDialog.vue'
  import GroupAnnouncementListDialog from '@/views/chat/components/group/AnnouncementListDialog.vue'
  import GroupAnnouncementMessageCard from '@/views/chat/components/group/AnnouncementMessageCard.vue'
  import GroupAnnouncementReadStatusDialog from '@/views/chat/components/group/AnnouncementReadStatusDialog.vue'
  import GroupUsersDialog from '@/views/chat/components/group/UsersDialog.vue'
  import { useFileUpload } from '@/views/chat/composables/file/useFileUpload'
  import { useAnnouncements as useGroupAnnouncements } from '@/views/chat/composables/group/useAnnouncements'
  import { useUsers as useGroupUsers } from '@/views/chat/composables/group/useUsers'
  import { useMessageDisplay } from '@/views/chat/composables/useMessageDisplay'
  import { useMessageRecall } from '@/views/chat/composables/useMessageRecall'
  import '@styles/common.less'
  import { storeToRefs } from 'pinia'
  import { computed, nextTick, onMounted, onUnmounted, ref, triggerRef, watch } from 'vue'
  import { useRouter } from 'vue-router'
  import { type VCardText } from 'vuetify/components'

  const props = defineProps<{
    user: User | undefined
  }>()
  const loginUserStore = useLoginUserStore()
  const { user: loginUser } = storeToRefs(loginUserStore)
  const websocketStore = useWebSocketStore()
  const secondaryPanelStore = useSecondaryPanelStore()
  const toast = useToast()

  // 语音通话（单聊）
  const voiceCallStore = useVoiceCallStore()
  const handleStartVoiceCall = () => {
    if (props.user) {
      voiceCallStore.makeCall(props.user)
    }
  }
  // 屏幕分享（单聊）
  const screenShareStore = useScreenShareStore()
  const handleStartScreenShare = () => {
    if (props.user) {
      screenShareStore.startShare(props.user)
    }
  }
  // 文件上传（composable）
  const {
    pendingFiles,
    uploading,
    uploadProgress,
    isDragover,
    addPendingFiles,
    handleDragOver,
    handleDragLeave,
    handleDrop,
    uploadSingleFile,
    removePendingFile,
    removeProcessedFiles,
  } = useFileUpload(
    () => props.user,
    () => loginUser.value
  )
  const isGroup = computed(() => props.user?.type === UserEnum.GROUP)
  // 对方在线状态（本地 ref，避免直接修改 props）
  const peerStatus = ref<UserStatusEnum>()

  const router = useRouter()
  // ========== 群成员 ==========
  const {
    showUsersDialog,
    groupUsers,
    showUserListDialog,
    userOnlineCount,
    userTotalCount,
    loadUserStatus,
    updateUserStatus,
    handleStatusEvent,
    openUsersDialog,
    showAddUserToGroupDialog,
    handleRemoveGroupUser,
  } = useGroupUsers({
    groupUid: () => props.user?.uid,
    loginUserUid: () => loginUser.value?.uid,
    showError: toast.errorFn('群成员操作失败'),
    onSelfRemoved: () => {
      window.dispatchEvent(new CustomEvent('refresh-contacts'))
      router.push('/')
    },
  })
  // 当前群组已有成员的 UID 列表
  const existingGroupMemberUids = computed(() => groupUsers.value.map((m) => m.uid))
  // 群成员 uid → 昵称 映射（渲染 @ 时把 uid 解析回昵称）
  const memberNameMap = computed<Record<string, string>>(() =>
    Object.fromEntries(groupUsers.value.map((u) => [u.uid, u.nickname || u.uid]))
  )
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
      toast.error(error?.message || '添加群成员失败')
    }
  }
  // ========== 群公告 ==========
  const {
    showAnnouncementListDialog,
    showAnnouncementDetailDialog,
    selectedAnnouncement,
    displayUnreadAnnouncements,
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
    handleAnnouncementEvent,
  } = useGroupAnnouncements({
    groupUid: () => props.user?.uid,
    showError: toast.errorFn('群公告操作失败'),
  })

  // 提取消息中的群公告卡片消息片段（无则 null）
  const getAnnouncementSystemSegment = (message: Message): AnnouncementSegment | null => {
    const seg = (message.content ?? []).find(
      (s): s is AnnouncementSegment => s.type === MessageSegmentType.ANNOUNCEMENT
    )
    return seg ?? null
  }

  // 点击公告系统卡片 → 打开公告详情（已删除的不响应）
  const handleSystemAnnouncementClick = (message: Message) => {
    const seg = getAnnouncementSystemSegment(message)
    if (!seg || seg.deleted === 1 || !seg.announcementId) return
    handleViewAnnouncement(seg.announcementId)
  }

  // 公告消息气泡的附加样式类
  const announcementCardClass = (message: Message): Record<string, boolean> => {
    const seg = getAnnouncementSystemSegment(message)
    if (!seg) return {}
    return {
      'announcement-bubble': true,
      'announcement-bubble--deleted': seg.deleted === 1,
    }
  }

  // 公告删除事件 → 本地会话流中对应公告卡片置灰显示「公告已删除」
  const markAnnouncementMessagesDeleted = (announcementId: number) => {
    for (const m of messages.value) {
      const seg = getAnnouncementSystemSegment(m)
      if (seg && seg.announcementId === announcementId && seg.deleted !== 1) {
        seg.deleted = 1
        updateMessage(m)
      }
    }
  }

  // 公告编辑 → 按消息ID仅将旧卡片置灰（新卡片同公告ID，需按消息ID区分）
  const markAnnouncementMessageDeletedById = (messageId: number) => {
    const items = displayItems.value
    for (let i = items.length - 1; i >= 0; i--) {
      const item = items[i]
      if (item.type === 'message') {
        const msg = item.message
        const seg = getAnnouncementSystemSegment(msg)
        if (seg && msg.id === messageId && seg.deleted !== 1) {
          seg.deleted = 1
          triggerRef(displayItems)
          return
        }
      }
    }
  }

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
    notifyChange,
  } = useMessageDisplay()

  const showLightbox = ref(false)
  const lightboxImages = ref<LightboxImage[]>([])
  const lightboxIndex = ref(0)

  // 是否为系统通知消息（是则返回居中展示文案，否则返回空串）
  const getNoticeContent = (message: Message): string => {
    const seg = (message.content ?? []).find((s) => s.type === MessageSegmentType.NOTICE) as
      | { content?: string }
      | undefined
    return seg?.content || ''
  }

  /** 收集所有消息中的所有图片（每条消息可有多张图，每张图一个条目） */
  const collectAllImageEntries = (): LightboxImage[] => {
    const entries: LightboxImage[] = []
    for (const m of messages.value) {
      const imageSegs = (m.content ?? []).filter(
        (s) => s.type === MessageSegmentType.IMAGE && s.url
      ) as ImageSegment[]
      for (const seg of imageSegs) {
        entries.push({ message: m, segment: seg })
      }
    }
    return entries
  }

  // 打开灯箱（由 MessageSegmentRenderer 触发，fileUid 定位到具体图片）
  const openLightboxBySegment = (message: Message, fileUid: string) => {
    const allEntries = collectAllImageEntries()
    if (allEntries.length === 0) return
    // 优先按 fileUid 定位到具体图片，其次按消息定位
    let idx = allEntries.findIndex((e) => e.segment.fileUid === fileUid)
    if (idx < 0) {
      idx = allEntries.findIndex(
        (e) =>
          (message.uid && e.message.uid === message.uid) ||
          (message.id > 0 && e.message.id === message.id)
      )
    }
    lightboxImages.value = allEntries
    lightboxIndex.value = idx >= 0 ? idx : 0
    showLightbox.value = true
  }

  // 打开图片编辑器（从图片灯箱）—— 委托给 ChatInputArea
  const chatInputAreaRef = ref<InstanceType<typeof ChatInputArea>>()
  const openEditorFromLightbox = (_message: Message, seg: ImageSegment) => {
    if (!seg?.url) return
    showLightbox.value = false
    chatInputAreaRef.value?.openEditor(seg.url, seg.fileName ?? 'unknown')
  }

  // 取消订阅函数
  let unsubscribeWs: (() => void) | null = null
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
  // 为每个联系人维护独立的输入框草稿（TipTap JSON，保留 @ 成员节点）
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

  /** 是否可回复：已落库（id > 0）即可，根消息已撤回仍可回复（消息列保留） */
  const canReplyMessage = (message: Message | null) => {
    if (!message) return false
    if (!message.id || message.id <= 0) return false
    return true
  }

  const handleContextReply = () => {
    const message = contextMenu.value.message
    contextMenu.value.show = false
    if (!message || !canReplyMessage(message)) return
    // 打开消息列并请求聚焦副面板输入框（ThreadPanelView 消费后聚焦）
    secondaryPanelStore.openThread(message, { focus: true })
  }

  /** 点击「n 条回复」行打开消息列 Tab（广播回复的 threadId 指向根消息列） */
  const openThreadPanel = (message: Message) => {
    secondaryPanelStore.openThread(message)
  }

  // 本面板真实计数过回复数的回复 id：撤回时据此回减，避免群聊撤回广播对未计数成员过度回减
  const countedReplyIds = new Set<number>()

  /**
   * 根消息回复数 +1（广播回复追加进流后、或非广播回复到达时）。
   * 撤回消息列回复时回减（仅回减本面板计数过的回复），全部撤回归零后回复数行自动隐藏；
   * 未读数不受影响，刷新后由服务端计数（c_status=0 过滤）校准。
   *
   * 回复数行出现使消息块变高：若用户贴底则跟随滚动到底部，
   * 避免消息块扩张导致滚动条脱离底部（与收到新消息时的行为一致）。
   */
  const incrementReplyCount = (message: Message) => {
    const root = messages.value.find((m) => m.id === message.threadId)
    if (!root) return
    root.replyCount = (root.replyCount ?? 0) + 1
    root.threadParticipants = [
      message.from,
      ...(root.threadParticipants ?? []).filter((p) => p.uid !== message.from.uid),
    ].slice(0, 3)
    countedReplyIds.add(message.id)
    notifyChange(root)
    // 等回复数行渲染完成后，贴底则滚动到底部
    nextTick(() => {
      if (isUserNearBottom.value) {
        scrollToBottom(false)
      }
    })
  }

  /** 撤回消息列回复后根消息回复数 -1（下限 0；头像列表不做本地重算）。回复数归零后行自动隐藏 */
  const decrementReplyCount = (threadId: number) => {
    const root = messages.value.find((m) => m.id === threadId)
    if (!root) return
    root.replyCount = Math.max(0, (root.replyCount ?? 1) - 1)
    notifyChange(root)
  }

  /** 转发时把 @成员/@所有人 段转成普通文本（目标会话不一定有原成员，且转发不应携带 @ 提醒语义） */
  const resolveForwardContent = (original: Message) => {
    return convertMentionsToText(original.content ?? [], memberNameMap.value)
  }

  const openMessageContextMenu = (event: MouseEvent, message: Message) => {
    // 发送中/失败未落库等：三项操作都不可用时不弹出空菜单（否则只剩一条白框）
    const hasAnyAction =
      canReplyMessage(message) || canForwardMessage(message) || canRecall(message)
    if (!hasAnyAction) {
      if (message.sendStatus === SendStatus.SENDING) {
        toast.info('消息发送中，请稍后再试')
      } else if (message.sendStatus === SendStatus.SEND_FAIL) {
        toast.info('消息发送失败，无法操作')
      }
      return
    }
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
          content: resolveForwardContent(original),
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
    editor: () => chatInputAreaRef.value?.editor,
    memberNameMap: () => memberNameMap.value,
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
    // 发送前先从编辑器取出文本/@ 段（避免上传期间编辑内容变化）
    const inputSegments = chatInputAreaRef.value?.getSegments() ?? []
    // modelValue 现在是 TipTap JSON 草稿，判断是否有内容需直接读编辑器文本
    const rawText = chatInputAreaRef.value?.getText() ?? ''
    const hasText = rawText.trim().length > 0
    const hasFiles = pendingFiles.value.length > 0

    if (!hasText && !hasFiles) {
      return
    }

    const segments: MessageSegment[] = []

    // 1. 上传文件 → 构建 image/file segments
    if (hasFiles) {
      uploading.value = true
      uploadProgress.value = 0
      const processed: number[] = []

      let uploadError: string | null = null

      for (let i = 0; i < pendingFiles.value.length; i++) {
        try {
          uploadProgress.value = 0
          const result = await uploadSingleFile(pendingFiles.value[i])
          segments.push(result.segment)
          processed.push(i)
        } catch (e: any) {
          // 提取后端返回的具体错误信息
          const err = e as { response?: { data?: { message?: string } }; message?: string }
          uploadError = (err?.response?.data?.message || err?.message) ?? null
          break
        }
      }

      removeProcessedFiles(processed)
      uploading.value = false
      uploadProgress.value = 0

      // 如果有文件上传失败，显示错误，不发送文本
      if (processed.length === 0 && hasFiles) {
        toast.error(uploadError || '文件上传失败，请重试')
        return
      }
    }

    // 2. 文本放最后（编辑器段 → 文本/@/@所有人 段）
    if (hasText) {
      const textSegments = trimBoundaryWhitespace(inputSegments)
      if (textSegments.length > 0) {
        segments.push(...textSegments)
      }
    }

    // 3. 构建一条混合消息
    if (segments.length > 0) {
      const message: Message = {
        id: 0,
        uid: toolService.getUuid(),
        from: loginUser.value!,
        to: props.user!,
        content: segments,
        timestamp: Date.now(),
        sendStatus: SendStatus.SENDING,
      }
      messages.value.push(message)
      appendMessage(message)
      try {
        await websocketStore.sendMessage(message)
      } catch (e) {
        const errMsg = e instanceof Error ? e.message : '消息发送失败'
        toast.error(errMsg)
      }
    }

    messageInput.value = ''
    chatInputAreaRef.value?.clearContent()
    scrollToBottom()
    isUserNearBottom.value = true
  }
  // 会话加载序号：快速切换联系人时，丢弃上一个会话尚未完成的加载结果，避免覆盖当前会话
  let loadSessionSeq = 0
  //监听当前交谈对象是否变化，重新初始化页面
  watch(
    () => [props.user],
    async () => {
      const sessionSeq = ++loadSessionSeq
      // 跨会话清空计数集合：同表内 id 跨会话会碰撞，避免误伤新会话的根消息
      countedReplyIds.clear()
      // 同步当前浏览对象（用于桌面通知判断）
      websocketStore.setCurrentViewingUid(props.user?.uid || null)

      // 初始化对方在线状态
      peerStatus.value = props.user?.status

      if (props.user?.uid) {
        isLoadingMessage.value = true
        // 重置分页状态
        hasMoreOlder.value = true
        hasMoreNewer.value = false
        isLoadingOlder.value = false
        isLoadingNewer.value = false
        hasTriedLoadOlder.value = false
        // 取得消息列表（默认加载最新20条，后端返回DESC需要反转）。
        // 群聊时与群成员加载并行：成员先就绪，消息里的 @ 昵称才能通过 memberNameMap 解析，
        // 避免切换群聊时消息先渲染、memberNameMap 还是上一个群的成员，导致 @ 显示成 UID。
        try {
          const [result] = await Promise.all([
            messageService.getLoginUserMessages({
              uid: props.user.uid,
              type: props.user.type,
              forward: false,
              limit: PAGE_SIZE,
            }),
            isGroup.value ? loadUserStatus() : Promise.resolve(),
          ])
          // 已切换到其他会话，丢弃过期的加载结果
          if (sessionSeq !== loadSessionSeq) return
          // 后端 forward=false 时 ORDER BY c_id DESC，反转后按时间正序显示
          messages.value = result.reverse()
          replaceAll(messages.value)
          if (messages.value.length < PAGE_SIZE) {
            hasMoreOlder.value = false
          }
          isLoadingMessage.value = false
          scrollToBottom(false)
          // 如果是群组，加载群公告
          if (isGroup.value) {
            await loadUnreadAnnouncements()
          }

          // 进入聊天时发送已读回执（仅当这批消息里存在未读）
          // 未读消息必然是最新的一批：单聊看对方发来的未读（排除自己已发送、read=0 的消息），
          // 群聊看已读游标之后的未读（游标在发送时自动推进，含自己的消息）。
          const hasUnread = messages.value.some((m) =>
            isGroup.value ? m.read === 0 : m.from.uid === props.user?.uid && m.read === 0
          )
          if (loginUser.value && hasUnread) {
            sendReadReceiptDebounced(getLastPersistedMessageId())
          }
        } catch (error: any) {
          if (sessionSeq !== loadSessionSeq) return
          toast.error(error?.message || '加载消息失败')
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
    // 用户/群消息表各自独立自增 id 会碰撞，先按会话类型过滤，避免其他会话的撤回/消息列回复误伤本会话消息
    if (message.to.type !== props.user?.type) return

    if (message.status === MessageStatus.RECALLED) {
      // 关闭可能正在展示的右键菜单，防止对方正在右键菜单时撤回后遗留白色浮层
      contextMenu.value.show = false
      const existingMessage = messages.value.find((m: Message) => m.id === message.id)
      if (existingMessage) {
        existingMessage.status = MessageStatus.RECALLED
        // 撤回 DTO 无 uid → 用 id 兜底匹配刷新（自己消息恒有 uid，也兼容）
        notifyChange(existingMessage)
      }
      // 撤回消息列回复 → 根消息回复数 -1：仅回减本面板计数过该回复的 id
      // （非广播回复从未进入主会话流，existingMessage 恒为 null；群聊撤回广播给全体成员，
      // 未计数过该回复的成员不得回减）。全部撤回归零后回复数行自动隐藏。
      if (message.threadId != null && countedReplyIds.delete(message.id)) {
        decrementReplyCount(message.threadId)
      }
      return
    }

    // 消息列回复（非广播）：不追加进主会话流，只更新对应根消息的回复数与参与者
    if (message.threadId != null && !message.broadcast) {
      incrementReplyCount(message)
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
      // 客户端消息带 uid（发送中 id=0）优先按 uid 匹配；服务端消息不带 uid，按 id 匹配
      const existingMessage =
        messages.value.find((m) => m.uid && m.uid === message.uid) ??
        messages.value.find((m) => m.id > 0 && m.id === message.id)
      if (existingMessage) {
        // 更新消息ID、时间戳和服务端补充的内容（如 url）
        existingMessage.id = message.id
        existingMessage.timestamp = message.timestamp
        existingMessage.content = message.content
        existingMessage.sendStatus = SendStatus.SEND_SUCCESS
        // 增量更新 displayItems 中对应项
        updateMessage(existingMessage)
        // URL 到达后占位符可能切换到加载中，高度变化需补滚
        if (isUserNearBottom.value) {
          scrollToBottom(false)
        }
      } else {
        messages.value.push(message)
        appendMessage(message)
        // 广播回复追加进主会话流后，其根消息的回复数同样 +1
        if (message.threadId != null) {
          incrementReplyCount(message)
        }
        // 仅当用户位于底部附近时才自动滚动到底部；向上翻看历史时新消息只追加、不把视图拽回底部
        if (isUserNearBottom.value) {
          scrollToBottom()
        }
        // 收到对方消息时自动发送已读回执
        if (message.from.uid !== loginUser.value?.uid && loginUser.value) {
          sendReadReceiptDebounced(message.id > 0 ? message.id : undefined)
        }
      }
    }
  }

  // 处理 WebSocket 事件（撤回失败、好友上下线、群公告变化等；公告事件字段较多故用 any）
  const handleEventMessage = (event: any) => {
    if (event.eventType === EventTypeEnum.RECALL_FAILED) {
      toast.error('撤回失败')
    }
    // 好友上下线
    if (
      event.eventType === EventTypeEnum.USER_ONLINE ||
      event.eventType === EventTypeEnum.USER_OFFLINE
    ) {
      const isOnline = event.eventType === EventTypeEnum.USER_ONLINE
      // 单聊：更新聊天头部状态文字
      if (event.userUid === props.user?.uid) {
        peerStatus.value = isOnline ? UserStatusEnum.ONLINE : UserStatusEnum.OFFLINE
      }
      // 群聊：更新群在线人数
      if (isGroup.value) {
        handleStatusEvent(event.userUid!, isOnline)
      }
    }
    // 群公告事件（仅当前群）
    if (isGroup.value && event.groupUid === props.user?.uid) {
      handleAnnouncementEvent(event)
      // 公告编辑 → 仅将旧卡片按消息ID置灰（新卡片由消息通道追加，二者同公告ID需按ID区分）
      if (event.eventType === EventTypeEnum.ANNOUNCEMENT_UPDATED && event.oldMessageId) {
        markAnnouncementMessageDeletedById(event.oldMessageId)
        if (isUserNearBottom.value) {
          scrollToBottom(false)
        }
      }
      // 公告删除 → 本地会话流中对应公告卡片置灰显示「公告已删除」
      if (event.eventType === EventTypeEnum.ANNOUNCEMENT_DELETED) {
        markAnnouncementMessagesDeleted(event.announcementId)
      }
    }
  }

  // 监听消息容器高度变化（输入框增高时容器缩小，保持在底部）
  let resizeObserver: ResizeObserver | null = null

  // 副面板开合会改变主面板宽度 → 消息重新换行、内容变高/变矮；
  // 若用户贴底，宽度变化后重新钉底，避免滚动条脱离底部（如刷新时面板恢复打开）
  watch(
    () => secondaryPanelStore.isOpen,
    () => {
      nextTick(() => {
        if (isUserNearBottom.value) {
          scrollToBottom(false)
        }
      })
    }
  )

  // 组件挂载后恢复滚动位置或滚动到底部，并订阅消息
  onMounted(() => {
    // 订阅 WebSocket 消息和事件
    unsubscribeWs = websocketStore.subscribe((type, data) => {
      if (type === 'message') handleReceivedMessage(data)
      if (type === 'event') handleEventMessage(data)
    })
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
    // 离开聊天 → 清除当前浏览对象，避免残留导致桌面通知/未读徽标被误判为"正在看"
    websocketStore.setCurrentViewingUid(null)
    // 组件卸载时取消订阅
    if (unsubscribeWs) {
      unsubscribeWs()
      unsubscribeWs = null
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
      toast.error(error?.message || '加载更早消息失败')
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
      toast.error(error?.message || '加载更新消息失败')
    } finally {
      isLoadingNewer.value = false
    }
  }
  // 滚动事件处理
  const SCROLL_THRESHOLD = 50 // 距离边缘的阈值（px）
  let scrollTimer: ReturnType<typeof setTimeout> | null = null
  const isUserNearBottom = ref(true)
  const handleScroll = () => {
    // 同步更新底部状态：防抖窗口（350ms）内保持最新值，
    // 避免图片加载触发滚动判断时误以为用户仍在底部
    const container = messageListContainerRef.value?.$el as HTMLDivElement
    if (container) {
      isUserNearBottom.value =
        container.scrollTop + container.clientHeight >= container.scrollHeight - SCROLL_THRESHOLD
    }
    if (scrollTimer) return
    scrollTimer = setTimeout(() => {
      scrollTimer = null
      const container = messageListContainerRef.value?.$el as HTMLDivElement
      if (!container) return
      // 滚动到顶部附近 → 加载更早的消息
      if (container.scrollTop <= SCROLL_THRESHOLD) {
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
  // 图片布局变化（加载完成/加载失败切换占位）后：仅当用户位于底部附近时才滚动到底部。
  // 否则向上翻看历史消息时，新加载的旧消息里的图片会触发滚动，把用户拽回底部最新消息。
  const handleImageLoaded = () => {
    if (!isUserNearBottom.value) return
    scrollToBottom(false)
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
  .message-col {
    min-width: 0;
  }
  .message-text {
    white-space: pre-wrap;
    word-break: break-word;
  }
  .message-link {
    color: rgb(var(--v-theme-primary));
    text-decoration: none;
    cursor: pointer;
  }
  .message-link:hover {
    text-decoration: underline;
    filter: brightness(0.85);
  }

  .message-card {
    /* 气泡内字体统一 15px，子元素（@ 标签等）通过继承生效 */
    font-size: 15px;
    border-radius: 12px;
    max-height: 550px;
    overflow-y: auto;
  }
  .message-sent {
    background-color: #e3fded;
    max-width: 45%;
    width: fit-content;
    margin-left: auto;
  }
  .message-received {
    background-color: #f5f5f5;
    max-width: 45%;
    width: fit-content;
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
  .notice-text {
    font-size: 12px;
    color: #999;
    padding: 2px 0;
    user-select: none;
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

  /* 公告消息气泡：比普通消息更宽（公告内容通常较长），可点击查看详情 */
  .message-card.announcement-bubble {
    max-width: 70%;
    cursor: pointer;
  }

  .announcement-bubble--deleted {
    opacity: 0.55;
    cursor: default !important;
  }

  .recalled-reedit-link {
    color: rgb(var(--v-theme-primary));
    cursor: pointer;
    margin-left: 8px;
  }

  .recalled-reedit-link:hover {
    filter: brightness(0.85);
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
  .thread-count-row {
    display: flex;
    align-items: center;
    gap: 6px;
    margin-top: 4px;
    padding: 2px 8px 2px 0;
    border-radius: 10px;
    cursor: pointer;
    font-size: 12px;
    color: rgba(var(--v-theme-on-surface), 0.6);
    width: fit-content;
  }
  .thread-count-row:hover {
    background: rgba(var(--v-theme-on-surface), 0.06);
    color: rgb(var(--v-theme-primary));
  }
  .thread-count-avatars {
    display: flex;
    align-items: center;
    padding-left: 8px;
  }
  .thread-count-avatar {
    border: 1px solid rgb(var(--v-theme-surface));
  }
  .thread-count-text {
    white-space: nowrap;
  }

  /* ===== 黑天模式：硬编码浅色覆盖为暗色，保证黑底上可读 ===== */
  .v-theme--dark .message-sent {
    background-color: rgba(76, 175, 80, 0.18);
  }
  .v-theme--dark .message-received {
    background-color: rgba(255, 255, 255, 0.08);
  }
  .v-theme--dark .date-separator-text {
    color: rgba(255, 255, 255, 0.55);
    background-color: rgba(255, 255, 255, 0.08);
  }
  .v-theme--dark .notice-text {
    color: rgba(255, 255, 255, 0.5);
  }
  .v-theme--dark .loading-indicator-text {
    color: rgba(255, 255, 255, 0.45);
  }
  .v-theme--dark .recalled-card {
    border: 1px dashed rgba(255, 255, 255, 0.3) !important;
    background-color: rgba(255, 255, 255, 0.06) !important;
  }
  .v-theme--dark .recall-context-menu {
    background: #2a2a2a;
    border: 1px solid rgba(255, 255, 255, 0.1);
    box-shadow: 0 2px 8px rgba(0, 0, 0, 0.5);
  }
  .v-theme--dark .recall-menu-item:hover {
    background: rgba(255, 255, 255, 0.08);
  }
  .v-theme--dark .recall-menu-icon {
    color: rgba(255, 255, 255, 0.7);
  }
  .v-theme--dark .recall-menu-label {
    color: rgba(255, 255, 255, 0.9);
  }
  .v-theme--dark .recall-menu-shortcut {
    color: rgba(255, 255, 255, 0.5);
  }

  /* 黑色主题色 + 黑天模式：聊天头部 color="primary" 图标（头像图标、群成员管理、群公告）
     在黑色主色下渲染为纯黑，与深色底几乎同色不可见，统一反白 */
  html.theme-black.theme-dark .chat-header-bar .v-icon,
  html.theme-black.theme-dark .chat-header-actions .v-btn {
    color: rgba(255, 255, 255, 0.78) !important;
  }

  /* 同场景下「在线 X / 总人数 Y」胶囊：文字用主色（黑）也一并反白 */
  html.theme-black.theme-dark .chat-header-count {
    color: rgba(255, 255, 255, 0.78) !important;
    background: rgba(255, 255, 255, 0.12) !important;
  }
</style>
