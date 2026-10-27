import { useLightbox } from '@/composables/useLightbox'
import { useToast } from '@/composables/useToast'
import { UserEventTypeEnum } from '@/enums/eventTypeEnum'
import { MessageStatus, SendStatus } from '@/enums/messageEnum'
import { UserEnum } from '@/enums/userEnum'
import messageService from '@/services/messageService'
import { useLoginUserStore } from '@/stores/loginUserStore'
import { useSecondaryPanelStore } from '@/stores/secondaryPanelStore'
import { useWebSocketStore } from '@/stores/websocketStore'
import type { Message, MessageSegment } from '@/types/message'
import type { User } from '@/types/user'
import { getAnnouncementSystemSegment } from '@/utils/announcementUtil'
import { isImage } from '@/utils/fileUtil'
import toolService from '@/utils/toolUtil'
import { useFileUpload } from '@/views/chat/composables/file/useFileUpload'
import { composeSendContent } from '@/views/chat/composables/message/composeSendContent'
import { sendTextAsFile } from '@/views/chat/composables/message/sendTextFile'
import { useMessageDisplay } from '@/views/chat/composables/message/useMessageDisplay'
import { useMessageForward } from '@/views/chat/composables/message/useMessageForward'
import { useMessageReaction } from '@/views/chat/composables/message/useMessageReaction'
import { useMessageRecall } from '@/views/chat/composables/message/useMessageRecall'
import { segmentsToEditableMarkdown } from '@/views/chat/domain/segmentsToEditableMarkdown'
import type {
  ChatHeaderLike,
  ChatInputAreaLike,
  ChatSessionCtx,
  MessageListLike,
  SessionPanelProps,
} from '@/views/chat/types/session'
import { storeToRefs } from 'pinia'
import type { Ref } from 'vue'
import { computed, nextTick, onMounted, onUnmounted, reactive, ref, triggerRef, watch } from 'vue'

const PAGE_SIZE = 20

interface ChatDeps {
  props: SessionPanelProps
  chatInputAreaRef: Ref<ChatInputAreaLike | undefined>
  messageListRef: Ref<MessageListLike | undefined>
  chatHeaderRef: Ref<ChatHeaderLike | undefined>
}

/**
 * 主聊天会话（chat 模式）行为：会话消息加载/分页、AI 流式预览、会话消息 WS、
 * 已读回执、回复数维护、公告置灰、本模式专属 watcher/生命周期。
 * 与 useThreadConversation 二选一实例化（mode 静态 ⇒ 每实例只运行一个 mode）。
 */
export function useChatConversation(deps: ChatDeps): ChatSessionCtx {
  const { props, chatInputAreaRef, messageListRef, chatHeaderRef } = deps
  const loginUserStore = useLoginUserStore()
  const { user: loginUser } = storeToRefs(loginUserStore)
  const websocketStore = useWebSocketStore()
  const secondaryPanelStore = useSecondaryPanelStore()
  const toast = useToast()

  // 滚动 / 输入聚焦（MessageList、ChatInputArea 经 ref 传入）
  const scrollBottom = (animate = true) => messageListRef.value?.scrollToBottom(animate)
  const isNearBottom = () => messageListRef.value?.isNearBottom?.() ?? false
  /** 搜索结果跳转：委托 MessageList 滚动到目标消息并临时高亮 */
  const scrollToMessage = (messageId: number) => {
    messageListRef.value?.scrollToMessage?.(messageId)
  }
  /** 用户贴底时把列表钉回底部（消息/回复数/布局变化后补滚） */
  const scrollIfNearBottom = (animate = true) => {
    if (isNearBottom()) scrollBottom(animate)
  }
  const focusInput = () => nextTick(() => chatInputAreaRef.value?.focusInput())

  // ============ 会话属性 ============
  const isGroup = computed(() => props.user?.type === UserEnum.GROUP)
  const chatType = computed<UserEnum>(() => (isGroup.value ? UserEnum.GROUP : UserEnum.USER))
  /** chat：无根消息（置顶/标题均不适用），恒 null 供模板共用绑定 */
  const root = ref<Message | null>(null)

  // ============ feed：会话消息 + 分页 ============
  const list = ref<Message[]>([])
  const {
    displayItems,
    replaceAll,
    appendMessage,
    prependMessages,
    appendMessages,
    updateMessage,
    notifyChange,
    handleAiStream,
    resetAiStream,
  } = useMessageDisplay()
  const isLoadingMessage = ref(false)
  const hasMoreOlder = ref(true)
  const hasMoreNewer = ref(false)
  const isLoadingOlder = ref(false)
  const isLoadingNewer = ref(false)
  const hasTriedLoadOlder = ref(false)

  // ============ 表情反应 ============
  const { reactions, toggleReaction, applyReactionEvent } = useMessageReaction({
    getMessages: () => list.value,
    getChatType: () => chatType.value,
    notifyChange,
  })

  /** 最旧已持久化 id（跳过发送中 id=0 的占位） */
  const getOldestPersistedId = (): number | null => {
    for (const m of list.value) {
      if (m.id > 0) return m.id
    }
    return null
  }
  /** 最新已持久化 id */
  const getNewestPersistedId = (): number | null => {
    for (let i = list.value.length - 1; i >= 0; i--) {
      if (list.value[i].id > 0) return list.value[i].id
    }
    return null
  }

  // ============ 输入草稿 / 广播勾选（按会话 UID 独立） ============
  const draftKey = computed(() => props.user?.uid ?? '')
  const messageInputs = ref<Record<string, string>>({})
  const messageInput = computed({
    get: () => (draftKey.value ? messageInputs.value[draftKey.value] || '' : ''),
    set: (value: string) => {
      if (draftKey.value) messageInputs.value[draftKey.value] = value
    },
  })
  const broadcastReplies = ref<Record<string, boolean>>({})
  const broadcastReply = computed({
    get: () => (draftKey.value ? (broadcastReplies.value[draftKey.value] ?? false) : false),
    set: (value: boolean) => {
      if (draftKey.value) broadcastReplies.value[draftKey.value] = value
    },
  })

  // ============ 群成员（chat：来自 ChatHeader 内群功能宿主 groupFeature） ============
  const groupUsers = computed<User[]>(() => chatHeaderRef.value?.groupFeature?.groupUsers ?? [])
  // 群成员 uid → 昵称 映射（渲染 @ 时把 uid 解析回昵称）
  const memberNameMap = computed<Record<string, string>>(
    () => chatHeaderRef.value?.groupFeature?.memberNameMap ?? {}
  )

  // ============ 文件上传 / 添加 ============
  const { uploading, uploadProgress, uploadSingleFile } = useFileUpload()
  /** 图片/文件统一在光标处行内插入 */
  const addPendingFiles = (files: FileList | File[]) => {
    for (const file of Array.from(files)) {
      if (isImage(file.type)) {
        chatInputAreaRef.value?.insertInlineImage(file)
      } else {
        chatInputAreaRef.value?.insertInlineFile(file)
      }
    }
  }

  // ============ 已读回执（防抖 300ms） ============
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

  // ============ 撤回 / 重编 ============
  const recallPeer = () => props.user
  const { canRecall, recall: doRecall } = useMessageRecall()
  /** 撤回：chat 无需补加载会话信息 */
  const recallMessage = async (message: Message) => {
    if (!canRecall(message)) return
    doRecall(message)
  }
  /** 重新编辑：把存储段还原成 markdown 写回编辑器，再聚焦输入框 */
  const reEditMessage = async (message: Message) => {
    const ed = chatInputAreaRef.value?.editor
    if (ed) {
      const md = segmentsToEditableMarkdown(message.content ?? [], memberNameMap.value)
      if (md) {
        ed.commands.clearContent()
        ed.commands.setContent(md, { contentType: 'markdown' })
      }
    }
    nextTick(() => chatInputAreaRef.value?.focusInput())
  }
  /** 回复：打开消息列并请求聚焦副面板输入框 */
  const handleItemReply = (message: Message) => {
    secondaryPanelStore.openThread(message, { focus: true })
  }

  // ============ 转发 / 灯箱 ============
  const { showForwardDialog, handleForward, handleForwardConfirm } = useMessageForward({
    currentUser: recallPeer,
    memberNameMap: () => memberNameMap.value,
    // 转发回当前会话：本地 push + 追加 + 滚到底（服务端不再回推给自己）
    onForwardedToSelf: (forwarded) => {
      list.value.push(forwarded)
      appendMessage(forwarded)
      scrollBottom()
    },
  })
  const {
    showLightbox,
    lightboxImages,
    lightboxIndex,
    openLightboxBySegment,
    openEditorFromLightbox,
  } = useLightbox({
    getMessages: () => list.value,
    onEdit: (url, fileName) => chatInputAreaRef.value?.openEditor(url, fileName),
  })

  // ============ 公告置灰 ============
  const markAnnouncementMessagesDeleted = (announcementId: number) => {
    for (const m of list.value) {
      const seg = getAnnouncementSystemSegment(m)
      if (seg && seg.announcementId === announcementId && seg.deleted !== 1) {
        seg.deleted = 1
        updateMessage(m)
      }
    }
  }
  // 公告编辑：按消息 ID 仅将旧卡片置灰（新卡片同公告 ID，需按消息 ID 区分）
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
  /** 公告编辑：置灰旧卡片，贴底时补滚 */
  const handleAnnouncementUpdated = (oldMessageId: number) => {
    markAnnouncementMessageDeletedById(oldMessageId)
    scrollIfNearBottom(false)
  }
  /** 公告卡片点击：交给 ChatHeader 内群功能宿主打开公告详情 */
  const handleAnnouncementClick = (announcementId: number) => {
    chatHeaderRef.value?.groupFeature?.view?.(announcementId)
  }

  // ============ 回复数维护 ============
  const incrementReplyCount = (message: Message) => {
    const rootMsg = list.value.find((m) => m.id === message.threadId)
    if (!rootMsg) return
    rootMsg.replyCount = (rootMsg.replyCount ?? 0) + 1
    rootMsg.threadParticipants = [
      message.from,
      ...(rootMsg.threadParticipants ?? []).filter((p) => p.uid !== message.from.uid),
    ].slice(0, 3)
    // 「有新回复」未读标记：仅关注者（message.follow）且不在看该消息列时点亮（与桌面通知同一门控）
    if (
      message.follow &&
      !secondaryPanelStore.isWatchingThread(isGroup.value ? 'group' : 'user', message.threadId!)
    ) {
      rootMsg.threadUnread = true
    }
    notifyChange(rootMsg)
    // 等回复数行渲染完成后，贴底则滚动到底部
    nextTick(() => scrollIfNearBottom(false))
  }
  const decrementReplyCount = (threadId: number) => {
    const rootMsg = list.value.find((m) => m.id === threadId)
    if (!rootMsg) return
    rootMsg.replyCount = Math.max(0, (rootMsg.replyCount ?? 1) - 1)
    notifyChange(rootMsg)
  }

  // ============ 分页 ============
  const loadOlderMessages = async () => {
    if (isLoadingOlder.value || !hasMoreOlder.value) return
    if (!props.user) return
    hasTriedLoadOlder.value = true
    const anchorId = getOldestPersistedId()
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
        const ascending = olderMessages.reverse()
        list.value = [...ascending, ...list.value]
        prependMessages(ascending)
        restoreScroll?.()
      }
    } catch (error: any) {
      toast.error(error?.message || '加载更早消息失败')
    } finally {
      isLoadingOlder.value = false
    }
  }
  const loadNewerMessages = async () => {
    if (!props.user) return
    if (isLoadingNewer.value || !hasMoreNewer.value) return
    const anchorId = getNewestPersistedId()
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
        list.value = [...list.value, ...newerMessages]
        appendMessages(newerMessages)
        await nextTick()
      }
    } catch (error: any) {
      toast.error(error?.message || '加载更新消息失败')
    } finally {
      isLoadingNewer.value = false
    }
  }

  // ============ 发送 ============
  const clearInput = () => {
    messageInput.value = ''
    chatInputAreaRef.value?.clearContent()
    scrollBottom()
  }

  const sendSegments = async (segments: MessageSegment[]): Promise<boolean> => {
    const to = props.user
    if (!to || !loginUser.value || segments.length === 0) {
      throw new Error('当前会话不可发送')
    }
    const message: Message = {
      id: 0,
      uid: toolService.getUuid(),
      from: loginUser.value,
      to,
      content: segments,
      timestamp: Date.now(),
      sendStatus: SendStatus.SENDING,
    }
    list.value.push(message)
    appendMessage(message)
    try {
      await websocketStore.sendMessage(message)
      return true
    } catch (error) {
      message.sendStatus = SendStatus.SEND_FAIL
      updateMessage(message)
      throw error
    }
  }

  const handleSend = async () => {
    if (!props.user) return
    const segments = await composeSendContent({
      getSegments: () => chatInputAreaRef.value?.getSegments() ?? [],
      getText: () => chatInputAreaRef.value?.getText() ?? '',
      uploading,
      uploadProgress,
      uploadSingleFile,
      error: (message) => toast.error(message),
    })
    // 无内容或上传失败中止（原因已在 composeSendContent 内 toast）→ 不发送
    if (segments.length === 0) return

    try {
      await sendSegments(segments)
      clearInput()
    } catch (e) {
      toast.error(e instanceof Error ? e.message : '消息发送失败')
    }
  }

  const sendTextFile = (text?: string) =>
    sendTextAsFile(
      {
        getText: () => chatInputAreaRef.value?.getText() ?? '',
        uploading,
        uploadProgress,
        uploadSingleFile,
        sendContent: async (content) => {
          await sendSegments(content)
        },
        clearInput,
        error: (message) => toast.error(message),
        success: (message) => toast.success(message),
      },
      text
    )

  // ============ WebSocket ============
  /** 会话消息：新消息追加 + 自己发送回显 + 撤回 + 回复数维护 */
  const handleReceivedMessage = (message: Message) => {
    // 用户/群消息表各自独立自增 id 会碰撞，先按会话类型过滤
    if (message.to.type !== props.user?.type) return

    if (message.status === MessageStatus.RECALLED) {
      const existingMessage = list.value.find((m: Message) => m.id === message.id)
      if (existingMessage) {
        existingMessage.status = MessageStatus.RECALLED
        notifyChange(existingMessage)
      }
      // 撤回消息列回复 → 根消息回复数 -1
      if (message.threadId != null) {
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
      (props.user &&
        message.from.uid === props.user.uid &&
        message.to.uid === loginUser.value?.uid) ||
      (message.from.uid === loginUser.value?.uid && message.to.uid === props.user?.uid) ||
      (isGroup.value && message.to.uid === props.user?.uid)

    if (isRelevantMessage) {
      // 检查消息是否已存在（避免重复添加）：客户端消息带 uid（发送中 id=0）按 uid 匹配；服务端消息按 id 匹配
      const existingMessage =
        list.value.find((m) => m.uid && m.uid === message.uid) ??
        list.value.find((m) => m.id > 0 && m.id === message.id)
      if (existingMessage) {
        existingMessage.id = message.id
        existingMessage.timestamp = message.timestamp
        existingMessage.content = message.content
        existingMessage.sendStatus = SendStatus.SEND_SUCCESS
        updateMessage(existingMessage)
        scrollIfNearBottom(false)
      } else {
        list.value.push(message)
        appendMessage(message)
        // 广播回复追加进主会话流后，其根消息的回复数同样 +1
        if (message.threadId != null) {
          incrementReplyCount(message)
        }
        // 仅当用户位于底部附近时才自动滚动到底部
        scrollIfNearBottom()
        // 收到对方消息时自动发送已读回执
        if (message.from.uid !== loginUser.value?.uid && loginUser.value) {
          sendReadReceiptDebounced(message.id > 0 ? message.id : undefined)
        }
      }
    }
  }
  /** AI 流式预览 */
  const handleAiStreamEvent = (event: any) => {
    if (!props.user) return
    if (event.eventType === UserEventTypeEnum.AI_STREAM_START) {
      if (event.to?.uid !== props.user.uid) return
      handleAiStream(event.streamId, 'start', event.from, props.user)
      scrollIfNearBottom(false)
    } else if (event.eventType === UserEventTypeEnum.AI_STREAM_PART) {
      handleAiStream(event.streamId, 'part', undefined, undefined, event.content)
      scrollIfNearBottom(false)
    } else if (event.eventType === UserEventTypeEnum.AI_STREAM_END) {
      handleAiStream(event.streamId, 'end')
    }
  }
  /** 用户头像变更（如机器人头像）：就地更新会话内该用户的全部消息头像 */
  const applyUserAvatarUpdate = (userUid: string, avatar: string) => {
    let changed: Message | null = null
    for (const m of list.value) {
      if (m.from.uid === userUid && m.from.avatar !== avatar) {
        m.from.avatar = avatar
        changed = m
      }
    }
    if (changed) notifyChange(changed)
  }
  /** WS 事件：撤回失败 / AI 流式 / 表情反应 */
  const handleEventMessage = (event: any) => {
    if (event.eventType === UserEventTypeEnum.RECALL_FAILED) {
      toast.error(event.message || '撤回失败')
    } else if (event.eventType === UserEventTypeEnum.SEND_FAILED) {
      const pending = list.value.find(
        (message) => message.uid === event.uid && message.sendStatus === SendStatus.SENDING
      )
      if (pending) {
        pending.sendStatus = SendStatus.SEND_FAIL
        updateMessage(pending)
        toast.error(event.message || '消息发送失败')
      }
    } else if (event.eventType === UserEventTypeEnum.MESSAGE_REACTION) {
      applyReactionEvent(event)
    } else if (event.eventType === UserEventTypeEnum.USER_AVATAR_UPDATED) {
      applyUserAvatarUpdate(event.userUid, event.avatar)
    } else if (
      event.eventType === UserEventTypeEnum.AI_STREAM_START ||
      event.eventType === UserEventTypeEnum.AI_STREAM_PART ||
      event.eventType === UserEventTypeEnum.AI_STREAM_END
    ) {
      handleAiStreamEvent(event)
      return
    }
  }
  const handleWsPayload = (type: string, data?: any) => {
    if (type === 'message') handleReceivedMessage(data as Message)
    if (type === 'event') handleEventMessage(data)
  }

  // ============ 会话级 watch（chat） ============
  // 会话加载序号：切换会话时丢弃过期的异步响应
  let loadSessionSeq = 0

  watch(
    () => [props.user?.uid, props.user?.type],
    ([uid]) => {
      if (uid) focusInput()
    },
    { immediate: true }
  )

  // 监听当前交谈对象变化：切换会话重载
  watch(
    () => [props.user, props.targetMessageId, props.targetMessageFocus],
    async () => {
      const sessionSeq = ++loadSessionSeq
      // 切换会话后旧会话的流式预览不再展示（replaceAll 已清掉临时气泡）
      resetAiStream()
      // 同步当前浏览对象（用于桌面通知判断）
      websocketStore.setCurrentViewingUid(props.user?.uid || null)

      if (props.user?.uid) {
        // 重复定位当前会话中已加载的消息时，只重放滚动与闪烁，不重新请求上下文
        const targetId = props.targetMessageId
        const targetAlreadyLoaded =
          targetId != null &&
          list.value.some(
            (m) =>
              m.id === targetId && m.to?.uid === props.user?.uid && m.to?.type === props.user?.type
          )
        if (targetId != null && targetAlreadyLoaded) {
          scrollToMessage(targetId)
          return
        }

        isLoadingMessage.value = true
        // 重置分页状态
        hasMoreOlder.value = true
        hasMoreNewer.value = false
        isLoadingOlder.value = false
        isLoadingNewer.value = false
        hasTriedLoadOlder.value = false
        try {
          // 搜索结果跳转：加载以目标消息为中心的上下文窗口，并滚动居中 + 高亮
          if (props.targetMessageId) {
            const context = await messageService.getMessageContext(
              props.targetMessageId,
              props.user.type
            )
            if (sessionSeq !== loadSessionSeq) return
            // 目标消息存在 → 加载上下文窗口并滚动居中；不存在/被撤回 → 静默回退为最新一批
            if (context.some((m) => m.id === props.targetMessageId)) {
              // 后端上下文窗口已升序
              list.value = context
              replaceAll(list.value)
              hasMoreOlder.value = true
              hasMoreNewer.value = true
              isLoadingMessage.value = false
              if (isGroup.value) {
                await chatHeaderRef.value?.groupFeature?.loadGroupSession?.()
              }
              scrollToMessage(props.targetMessageId)
              // 跳转到会话面板即视为进入会话：群聊推进到最新，单聊整体置已读
              sendReadReceiptDebounced()
              return
            }
          }

          // 等一帧确保 ChatHeader ref 可读
          await nextTick()
          const [result] = await Promise.all([
            messageService.getLoginUserMessages({
              uid: props.user.uid,
              type: props.user.type,
              forward: false,
              limit: PAGE_SIZE,
            }),
            // 群聊：并行加载群成员/未读公告
            isGroup.value
              ? chatHeaderRef.value?.groupFeature?.loadGroupSession?.()
              : Promise.resolve(),
          ])
          // 已切换到其他会话，丢弃过期的加载结果
          if (sessionSeq !== loadSessionSeq) return
          // 后端 forward=false 时 ORDER BY c_id DESC，反转后按时间正序显示
          list.value = result.reverse()
          replaceAll(list.value)
          if (list.value.length < PAGE_SIZE) {
            hasMoreOlder.value = false
          }
          isLoadingMessage.value = false
          scrollBottom(false)

          // 进入聊天时发送已读回执（仅当这批消息里存在未读）
          const hasUnread = list.value.some((m) =>
            isGroup.value ? m.read === 0 : m.from.uid === props.user?.uid && m.read === 0
          )
          if (loginUser.value && hasUnread) {
            sendReadReceiptDebounced(getNewestPersistedId() ?? undefined)
          }
        } catch (error: any) {
          if (sessionSeq !== loadSessionSeq) return
          toast.error(error?.message || '加载消息失败')
          isLoadingMessage.value = false
        }
      }
    },
    { immediate: true }
  )
  // 正在看某消息列 → 清除主会话中对应根消息的「有新回复」标记
  watch(
    () => [secondaryPanelStore.activeKey, secondaryPanelStore.panelFocused],
    () => {
      const chatTypeForStore = isGroup.value ? 'group' : 'user'
      for (const m of list.value) {
        if (m.threadUnread && secondaryPanelStore.isWatchingThread(chatTypeForStore, m.id)) {
          m.threadUnread = false
          notifyChange(m)
        }
      }
    }
  )
  // 副面板开合改变主面板宽度 → 消息重新换行变高/矮；贴底时重新钉底
  watch(
    () => secondaryPanelStore.isOpen,
    () => {
      nextTick(() => scrollIfNearBottom(false))
    }
  )

  // ============ 生命周期 ============
  let unsubscribeWs: (() => void) | null = null
  onMounted(() => {
    unsubscribeWs = websocketStore.subscribe(handleWsPayload)
  })
  onUnmounted(() => {
    // 离开聊天 → 清除当前浏览对象，避免残留导致桌面通知/未读徽标被误判为"正在看"
    websocketStore.setCurrentViewingUid(null)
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

  // ── 分组打包：把扁平状态按「子组件关注面」归成 5 组（见 SessionCtxCommon），
  //    壳只解构这几组再整体下发给 MessageList/ChatInputArea/弹窗。reactive() 打包
  //    ref/computed ⇒ 壳/子组件读组内成员即得解包值且保持响应性（无需逐字段中转）。
  const feed = reactive({
    items: displayItems,
    isGroup,
    memberNameMap,
    reactions,
  })
  const paging = reactive({
    rootMessage: root,
    isLoadingOlder,
    hasMoreOlder,
    hasTriedLoadOlder,
    isLoadingNewer,
    enableNewer: true,
    doneImmediate: false,
    topDoneText: '消息已到顶部',
    showThreadInfo: true,
    loadOlderMessages,
    loadNewerMessages,
  })
  const messageActions = reactive({
    canRecall,
    recallMessage,
    reEditMessage,
    handleItemReply,
    handleForward,
    openLightboxBySegment,
    handleAnnouncementClick,
    toggleReaction,
  })
  const composer = reactive({
    draftKey: computed(() => props.user?.uid ?? ''),
    chatType,
    disabled: false,
    mentionUsers: computed(() => (isGroup.value ? groupUsers.value : [])),
    placeholder: '请输入消息',
    uploading,
    uploadProgress,
    send: handleSend,
    sendTextFile,
    addPendingFiles,
  })
  const modals = reactive({
    showLightbox,
    lightboxImages,
    lightboxIndex,
    openEditorFromLightbox,
    showForwardDialog,
    handleForwardConfirm,
  })

  return {
    feed,
    paging,
    messageActions,
    composer,
    modals,
    isLoadingMessage,
    messageInput,
    broadcastReply,
    markAnnouncementMessagesDeleted,
    handleAnnouncementUpdated,
  }
}
