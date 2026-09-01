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
      <ChatHeader
        :user="props.user"
        :is-group="isGroup"
        :online-count="userOnlineCount"
        :total-count="userTotalCount"
        @open-manage="manageCenterRef?.open()"
        @open-announcements="announcementCenterRef?.openList()"
      />
      <!-- 群公告（横幅 + 弹窗）：父级仅传身份，内部自取 useAnnouncements -->
      <AnnouncementCenter
        ref="announcementCenterRef"
        :group-uid="isGroup ? props.user?.uid : undefined"
      />
      <!-- 消息列表（渲染 + 分页滚动 + 图片加载补滚；数据与取数仍在父级） -->
      <MessageList
        ref="messageListRef"
        :items="displayItems"
        :is-group="isGroup"
        :member-name-map="memberNameMap"
        :member-role-map="memberRoleMap"
        :is-loading-older="isLoadingOlder"
        :has-more-older="hasMoreOlder"
        :has-tried-load-older="hasTriedLoadOlder"
        :is-loading-newer="isLoadingNewer"
        :can-recall="canRecall"
        :can-re-edit="canReEdit"
        @load-older="loadOlderMessages"
        @load-newer="loadNewerMessages"
        @forward="handleForward"
        @recall="recallMessage"
        @re-edit="reEditMessage"
        @reply="handleReply"
        @lightbox="openLightboxBySegment"
        @announcement-click="announcementCenterRef?.view($event)"
      />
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
  <!-- 群管理（信息/成员/添加成员）：父级仅传身份与成员数据，脚本侧通过 ref 驱动 -->
  <GroupManageCenter
    ref="manageCenterRef"
    :group-uid="props.user?.uid || ''"
    :group-name="props.user?.nickname || ''"
    :group-avatar="props.user?.avatar"
    :users="groupUsers"
    :login-user-uid="loginUser?.uid || ''"
    @self-removed="handleSelfRemoved"
    @group-updated="handleGroupInfoUpdated"
    @refresh="loadUserStatus"
  />
  <!-- 转发消息 -->
  <contact-overview-dialog
    v-model="showForwardDialog"
    mode="forward"
    :exclude-uids="loginUser?.uid ? [loginUser.uid] : []"
    @confirm="handleForwardConfirm"
  ></contact-overview-dialog>
</template>
<script lang="ts" setup>
  import ContactOverviewDialog from '@/components/ContactOverviewDialog.vue'
  import ImageLightbox, { type LightboxImage } from '@/components/ImageLightbox.vue'
  import { useToast } from '@/composables/useToast'
  import { EventTypeEnum } from '@/enums/eventTypeEnum'
  import { MessageSegmentType, MessageStatus, SendStatus } from '@/enums/messageEnum'
  import { GroupRoleEnum, UserEnum } from '@/enums/userEnum'
  import messageService from '@/services/messageService'
  import { useLoginUserStore } from '@/stores/loginUserStore'
  import { useScreenShareStore } from '@/stores/screenShareStore'
  import { useSecondaryPanelStore } from '@/stores/secondaryPanelStore'
  import { useVoiceCallStore } from '@/stores/voiceCallStore'
  import { useWebSocketStore } from '@/stores/websocketStore'
  import type { ImageSegment, MessageSegment } from '@/types/message'
  import { type Message } from '@/types/message'
  import { type User } from '@/types/user'
  import { getAnnouncementSystemSegment } from '@/utils/announcementUtil'
  import { convertMentionsToText, trimBoundaryWhitespace } from '@/utils/mentionUtil'
  import toolService from '@/utils/toolUtil'
  import AnnouncementCenter from '@/views/chat/components/group/AnnouncementCenter.vue'
  import GroupManageCenter from '@/views/chat/components/group/GroupManageCenter.vue'
  import ChatHeader from '@/views/chat/components/header/ChatHeader.vue'
  import ChatInputArea from '@/views/chat/components/input/ChatInputArea.vue'
  import MessageList from '@/views/chat/components/message/MessageList.vue'
  import { useFileUpload } from '@/views/chat/composables/file/useFileUpload'
  import { useUsers as useGroupUsers } from '@/views/chat/composables/group/useUsers'
  import { useMessageDisplay } from '@/views/chat/composables/message/useMessageDisplay'
  import { useMessageRecall } from '@/views/chat/composables/message/useMessageRecall'
  import '@styles/common.less'
  import { storeToRefs } from 'pinia'
  import { computed, nextTick, onMounted, onUnmounted, ref, triggerRef, watch } from 'vue'
  import { useRouter } from 'vue-router'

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
    removePendingFile,
    uploadAllPending,
  } = useFileUpload(() => props.user)
  const isGroup = computed(() => props.user?.type === UserEnum.GROUP)
  // 群公告功能封装（横幅 + 弹窗）：父级仅传身份，脚本侧通过 ref 驱动
  const announcementCenterRef = ref<InstanceType<typeof AnnouncementCenter>>()
  // 群管理功能封装（信息/成员/添加成员）：父级仅传身份与成员数据，脚本侧通过 ref 驱动
  const manageCenterRef = ref<InstanceType<typeof GroupManageCenter>>()
  // 消息列表（滚动/分页/补滚等容器行为由 MessageList 自持，父级通过 ref 调用其暴露的 API）
  const messageListRef = ref<InstanceType<typeof MessageList>>()
  const router = useRouter()
  // ========== 群成员 ==========
  // useUsers 实例：面板自用（在线统计/状态事件/成员昵称映射/@ 提及）
  const usersApi = useGroupUsers({
    groupUid: () => props.user?.uid,
    showError: toast.errorFn('群成员操作失败'),
  })
  const { groupUsers, userOnlineCount, userTotalCount, loadUserStatus, handleStatusEvent } =
    usersApi
  // 群成员 uid → 昵称 映射（渲染 @ 时把 uid 解析回昵称）
  const memberNameMap = computed<Record<string, string>>(() =>
    Object.fromEntries(groupUsers.value.map((u) => [u.uid, u.nickname || u.uid]))
  )
  // 群成员 uid → 角色 映射（渲染群主/管理员徽标）
  const memberRoleMap = computed<Record<string, GroupRoleEnum>>(() =>
    Object.fromEntries(
      groupUsers.value.filter((u) => u.groupRole !== undefined).map((u) => [u.uid, u.groupRole!])
    )
  )
  // 被移出群组/群组被删除 → 刷新联系人并回到首页
  const handleSelfRemoved = () => {
    window.dispatchEvent(new CustomEvent('refresh-contacts'))
    router.push('/')
  }

  // 群信息（名称/头像）变更 → 走既有事件同步聊天头部、会话列表与群管理对话框
  const handleGroupInfoUpdated = (info: { name: string; avatar?: string }) => {
    window.dispatchEvent(new CustomEvent('refresh-contacts'))
    window.dispatchEvent(
      new CustomEvent('group-info-updated', {
        detail: { uid: props.user?.uid, name: info.name, avatar: info.avatar ?? null },
      })
    )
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

  /** 转发（MessageItem 已守卫可转发性） */
  const handleForward = (message: Message) => {
    forwardingMessage.value = message
    showForwardDialog.value = true
  }

  /** 回复（MessageItem 发射）：打开消息列并请求聚焦副面板输入框（ThreadPanelView 消费后聚焦） */
  const handleReply = (message: Message) => {
    secondaryPanelStore.openThread(message, { focus: true })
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
      if (messageListRef.value?.isNearBottom()) {
        messageListRef.value?.scrollToBottom(false)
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
          messageListRef.value?.scrollToBottom()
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

    // 1. 上传文件 → 构建 image/file segments（全部失败时中止发送）
    if (hasFiles) {
      const { segments: fileSegments, uploadError } = await uploadAllPending()
      if (fileSegments.length === 0) {
        toast.error(uploadError || '文件上传失败，请重试')
        return
      }
      segments.push(...fileSegments)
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
    // scrollToBottom 内部会同步置贴底标记
    messageListRef.value?.scrollToBottom()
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
          messageListRef.value?.scrollToBottom(false)
          // 如果是群组，加载群公告横幅（未读数）
          if (isGroup.value) {
            await announcementCenterRef.value?.loadUnread()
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
      // 右键菜单随 MessageItem 内部处理（消息被撤回时自动关闭，防白色浮层遗留）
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
        if (messageListRef.value?.isNearBottom()) {
          messageListRef.value?.scrollToBottom(false)
        }
      } else {
        messages.value.push(message)
        appendMessage(message)
        // 广播回复追加进主会话流后，其根消息的回复数同样 +1
        if (message.threadId != null) {
          incrementReplyCount(message)
        }
        // 仅当用户位于底部附近时才自动滚动到底部；向上翻看历史时新消息只追加、不把视图拽回底部
        if (messageListRef.value?.isNearBottom()) {
          messageListRef.value?.scrollToBottom()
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
      // 群聊：更新群在线人数
      if (isGroup.value) {
        handleStatusEvent(event.userUid!, isOnline)
      }
    }
    // 群事件（仅当前群）：公告/信息/成员/角色变更
    if (isGroup.value && event.groupUid === props.user?.uid) {
      announcementCenterRef.value?.handleEvent(event)
      // 公告编辑 → 仅将旧卡片按消息ID置灰（新卡片由消息通道追加，二者同公告ID需按ID区分）
      if (event.eventType === EventTypeEnum.ANNOUNCEMENT_UPDATED && event.oldMessageId) {
        markAnnouncementMessageDeletedById(event.oldMessageId)
        if (messageListRef.value?.isNearBottom()) {
          messageListRef.value?.scrollToBottom(false)
        }
      }
      // 公告删除 → 本地会话流中对应公告卡片置灰显示「公告已删除」
      if (event.eventType === EventTypeEnum.ANNOUNCEMENT_DELETED) {
        markAnnouncementMessagesDeleted(event.announcementId)
      }
      // 群信息变更（名称/头像）→ 同步聊天头部、会话列表与群管理对话框
      if (event.eventType === EventTypeEnum.GROUP_UPDATED) {
        handleGroupInfoUpdated({ name: event.name, avatar: event.avatar })
      }
      // 群成员/角色变更 → 刷新成员列表、在线统计与角色徽标
      if (
        event.eventType === EventTypeEnum.GROUP_USER_CHANGED ||
        event.eventType === EventTypeEnum.GROUP_ROLE_CHANGED
      ) {
        loadUserStatus()
      }
    }
  }

  // 副面板开合会改变主面板宽度 → 消息重新换行、内容变高/变矮；
  // 若用户贴底，宽度变化后重新钉底，避免滚动条脱离底部（如刷新时面板恢复打开）
  watch(
    () => secondaryPanelStore.isOpen,
    () => {
      nextTick(() => {
        if (messageListRef.value?.isNearBottom()) {
          messageListRef.value?.scrollToBottom(false)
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
  })
  onUnmounted(() => {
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
        // 保存当前滚动高度，用于恢复滚动位置（MessageList 内部 capture + restore）
        const restoreScroll = messageListRef.value?.preserveScrollOnPrepend()
        // 后端返回 DESC 顺序（最新在前），反转后按时间正序插入头部
        const ascending = olderMessages.reverse()
        messages.value = [...ascending, ...messages.value]
        prependMessages(ascending)
        // 恢复滚动位置，避免页面跳动
        restoreScroll?.()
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
</script>
<style scoped>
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
