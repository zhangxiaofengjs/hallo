import { useLightbox } from '@/composables/useLightbox'
import { useToast } from '@/composables/useToast'
import { UserEventTypeEnum } from '@/enums/eventTypeEnum'
import { MessageStatus, SendStatus } from '@/enums/messageEnum'
import { UserEnum } from '@/enums/userEnum'
import messageService from '@/services/messageService'
import threadService from '@/services/threadService'
import { useLoginUserStore } from '@/stores/loginUserStore'
import { useSecondaryPanelStore } from '@/stores/secondaryPanelStore'
import { useWebSocketStore } from '@/stores/websocketStore'
import type { Message, MessageSegment } from '@/types/message'
import { isImage } from '@/utils/fileUtil'
import { buildThreadTitleSuffix, truncateThreadTitleName } from '@/utils/threadUtil'
import toolService from '@/utils/toolUtil'
import { useFileUpload } from '@/views/chat/composables/file/useFileUpload'
import { useUsers as useGroupUsers } from '@/views/chat/composables/group/useUsers'
import { composeSendContent } from '@/views/chat/composables/message/composeSendContent'
import { sendTextAsFile } from '@/views/chat/composables/message/sendTextFile'
import { useMessageDisplay } from '@/views/chat/composables/message/useMessageDisplay'
import { useMessageForward } from '@/views/chat/composables/message/useMessageForward'
import { useMessageReaction } from '@/views/chat/composables/message/useMessageReaction'
import { useMessageRecall } from '@/views/chat/composables/message/useMessageRecall'
import { segmentsToEditableMarkdown } from '@/views/chat/domain/segmentsToEditableMarkdown'
import type {
  ChatInputAreaLike,
  MessageListLike,
  SessionPanelProps,
  ThreadSessionCtx,
} from '@/views/chat/types/session'
import { storeToRefs } from 'pinia'
import type { Ref } from 'vue'
import { computed, nextTick, onMounted, onUnmounted, reactive, ref, watch } from 'vue'

const PAGE_SIZE = 20

interface ThreadDeps {
  props: SessionPanelProps
  chatInputAreaRef: Ref<ChatInputAreaLike | undefined>
  messageListRef: Ref<MessageListLike | undefined>
}

/**
 * 消息列会话（thread 模式）行为：根消息/回复加载、关注、已读游标推进、回复 WS、
 * 本模式专属 watcher/生命周期。与 useChatConversation 二选一实例化（mode 静态 ⇒
 * 每个组件实例只运行一个 mode，各自的 feed/草稿/分页状态互不共享）。
 */
export function useThreadConversation(deps: ThreadDeps): ThreadSessionCtx {
  const { props, chatInputAreaRef, messageListRef } = deps
  const loginUserStore = useLoginUserStore()
  const { user: loginUser } = storeToRefs(loginUserStore)
  const websocketStore = useWebSocketStore()
  const secondaryPanelStore = useSecondaryPanelStore()
  const toast = useToast()

  // 滚动 / 输入聚焦（MessageList、ChatInputArea 经 ref 传入）
  const scrollBottom = (animate = true) => messageListRef.value?.scrollToBottom(animate)
  const isNearBottom = () => messageListRef.value?.isNearBottom?.() ?? false
  const focusInput = () => nextTick(() => chatInputAreaRef.value?.focusInput())
  /** 面板从 width:0 展开时先经历 visibility/width 动画，焦点等两帧后 DOM 可见再落点 */
  const focusInputAfterPanelOpen = () => {
    requestAnimationFrame(() => {
      requestAnimationFrame(() => focusInput())
    })
  }
  /** 用户贴底时把列表钉回底部（消息/布局变化后补滚） */
  const scrollIfNearBottom = (animate = true) => {
    if (isNearBottom()) scrollBottom(animate)
  }

  // ============ 激活 / 关注 / 根消息状态 ============
  const tab = computed(() => props.tab)
  /** 搜索结果定位的回复 id；加载/滚动完成后清空，避免复用 Tab 时重复定位 */
  const targetMessageId = computed(() => tab.value?.targetMessageId ?? null)
  const isTabActive = computed(() => secondaryPanelStore.isTabActive(tab.value?.key ?? ''))
  /** 正在看本消息列：Tab 激活 ∧ 副面板有焦点（click 语义）。已读推进/红点亮灭均以此为准 */
  const watching = computed(() => isTabActive.value && secondaryPanelStore.panelFocused)
  /** 根消息：挂载时并发加载（校正标题/供发送撤回），气泡推迟到 hasMoreOlder 翻尽后由 MessageList 置顶渲染 */
  const root = ref<Message | null>(null)
  const rootRecalled = computed(() => root.value?.status === MessageStatus.RECALLED)
  const followed = ref(false)
  const followLoading = ref(false)
  /** 本次挂载是否处于激活态（onMounted 同步读 isTabActive）：仅「打开该消息列」的挂载推进游标 */
  let mountedActivated = false
  /** 上次成功推送的游标 id：游标未前进（无新回复）时跳过请求 */
  let lastPushedReadId = 0
  /** 消息列加载序号：搜索定位与最新一页并发时，丢弃过期响应，避免旧结果覆盖目标上下文 */
  let replyLoadSeq = 0

  // ============ 会话属性 ============
  const isGroup = computed(() => tab.value?.chatType === 'group')
  const chatType = computed<UserEnum>(() => (isGroup.value ? UserEnum.GROUP : UserEnum.USER))

  // 头部标题：会话名 14 字截断 + 消息列 id 兜底
  const headerTitle = computed(() => {
    if (root.value) {
      return truncateThreadTitleName(root.value.to.nickname, 14) || `消息列 ${root.value.id}`
    }
    return tab.value?.title ?? ''
  })

  // ============ feed：回复列表 + 分页 ============
  const list = ref<Message[]>([])
  const {
    displayItems,
    replaceAll,
    appendMessage,
    appendMessages,
    prependMessages,
    updateMessage,
    notifyChange,
  } = useMessageDisplay()

  // ============ 表情反应 ============
  const { reactions, toggleReaction, applyReactionEvent } = useMessageReaction({
    getMessages: () => [...(root.value ? [root.value] : []), ...list.value],
    getChatType: () => chatType.value,
    notifyChange,
  })

  const isLoadingOlder = ref(false)
  const hasMoreOlder = ref(true)
  const hasTriedLoadOlder = ref(false)
  const isLoadingNewer = ref(false)
  const hasMoreNewer = ref(false)
  const isLoadingMessage = ref(false)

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

  // ============ 输入草稿 / 广播勾选（按 Tab 标识独立） ============
  const draftKey = computed(() => (tab.value ? `${tab.value.chatType}:${tab.value.threadId}` : ''))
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

  // ============ 群成员（thread：根消息就绪后按群 UID 自行拉取） ============
  const {
    groupUsers: threadGroupUsers,
    memberNameMap,
    loadUserStatus,
  } = useGroupUsers({
    groupUid: () => (isGroup.value ? root.value?.to.uid : undefined),
    showError: (error) => toast.error((error as Error)?.message || '群成员加载失败'),
  })
  const groupUsers = computed(() => threadGroupUsers.value)

  // ============ 文件上传 / 添加 ============
  const { uploading, uploadProgress, uploadSingleFile } = useFileUpload()
  /** 图片/文件统一在光标处行内插入（附件栏已移除；图片显缩略图、文件显文件名 chip） */
  const addPendingFiles = (files: FileList | File[]) => {
    if (rootRecalled.value) {
      toast.error('根消息已撤回，无法回复')
      return
    }
    for (const file of Array.from(files)) {
      if (isImage(file.type)) {
        chatInputAreaRef.value?.insertInlineImage(file)
      } else {
        chatInputAreaRef.value?.insertInlineFile(file)
      }
    }
  }

  // ============ 已读游标推进 ============
  /** watching 或激活挂载回复加载完 → threadService.markRead，游标不前进则跳过请求 */
  const markThreadRead = () => {
    if (!tab.value) return
    const last = [...list.value].reverse().find((m) => m.id > 0)
    if (!last || last.id <= lastPushedReadId) return
    const targetId = last.id
    threadService
      .markRead(tab.value.chatType, tab.value.threadId, targetId)
      .then(() => {
        lastPushedReadId = targetId
      })
      .catch((e) => toast.error((e as Error)?.message || '已读状态同步失败'))
  }

  // ============ 根消息 / 回复加载 ============
  let rootLoadPromise: Promise<void> | null = null
  const doLoadRoot = async () => {
    if (!tab.value) return
    try {
      const m = await messageService.getMessageById(tab.value.threadId, tab.value.chatType)
      if (!m) {
        throw new Error('消息列消息不存在')
      }
      root.value = m
      // 标题 = 会话名（超 5 字截断）+ 内容前缀；后缀单独存储，Tab 名称可收缩、后缀不被截断
      const base = truncateThreadTitleName(m.to.nickname) || `消息列 ${m.id}`
      const suffix = buildThreadTitleSuffix(m.content ?? [], m.status)
      secondaryPanelStore.setTabTitle(tab.value.key, base, suffix)
      if (isGroup.value) {
        loadUserStatus()
      }
      // 气泡渲染推迟到翻到最顶部：显示与视口恢复由共享 MessageList 处理
    } catch (error) {
      toast.error((error as Error)?.message || '消息列加载失败')
      // 懒校验失败（消息已被清理/会话已删）→ 自动关闭该 Tab
      await secondaryPanelStore.closeTab(tab.value.key)
    }
  }
  const loadRootMessage = () => {
    if (root.value) return Promise.resolve()
    if (!rootLoadPromise) {
      rootLoadPromise = doLoadRoot().finally(() => {
        rootLoadPromise = null
      })
    }
    return rootLoadPromise
  }
  /** 搜索结果跳转：加载目标回复为中心的窗口并滚动定位 */
  const loadTargetReplies = async () => {
    const targetId = targetMessageId.value
    if (!tab.value || !targetId) return false
    const seq = ++replyLoadSeq
    try {
      const before = 10
      const after = 10
      const context = await messageService.getMessageContext(
        targetId,
        tab.value.chatType,
        before,
        after
      )
      if (seq !== replyLoadSeq) return true
      const targetIndex = context.findIndex((m) => m.id === targetId)
      if (targetIndex < 0) {
        throw new Error('目标消息不存在')
      }
      list.value = context
      replaceAll(list.value)
      // 后端已按实际消息条数截取：不足 before/after 才说明该方向到底
      hasMoreOlder.value = targetIndex >= before
      hasMoreNewer.value = context.length - targetIndex - 1 >= after
      hasTriedLoadOlder.value = false
      await nextTick()
      messageListRef.value?.scrollToMessage?.(targetId)
      if (tab.value.targetMessageId === targetId) {
        tab.value.targetMessageId = null
      }
      return true
    } catch (error) {
      if (seq !== replyLoadSeq) return true
      toast.error((error as Error)?.message || '回复定位失败')
      return false
    }
  }

  /** 初次加载：最新一批回复（uid 后端忽略，会话上下文按根消息推导，无需先加载根消息） */
  const loadReplies = async () => {
    if (!tab.value) return
    if (await loadTargetReplies()) return
    const seq = ++replyLoadSeq
    try {
      const result = await messageService.getThreadReplies({
        uid: '',
        type: tab.value.chatType,
        rootId: tab.value.threadId,
        forward: false,
        limit: PAGE_SIZE,
      })
      if (seq !== replyLoadSeq) return
      list.value = result.reverse()
      replaceAll(list.value)
      hasMoreNewer.value = false
      if (list.value.length < PAGE_SIZE) {
        hasMoreOlder.value = false
      }
      scrollBottom(false)
      // 打开消息列即视为已读到最新：激活态挂载时回复加载完即推进游标，不依赖 watching（焦点）
      if (mountedActivated) {
        markThreadRead()
      }
    } catch (error) {
      toast.error((error as Error)?.message || '回复加载失败')
    }
  }

  // ============ 关注状态 ============
  const loadFollowStatus = async () => {
    if (!tab.value) return
    try {
      followed.value = await threadService.getFollowStatus(tab.value.chatType, tab.value.threadId)
    } catch (error) {
      toast.error((error as Error)?.message || '关注状态加载失败')
    }
  }
  const handleFollowToggle = async () => {
    if (!tab.value) return
    followLoading.value = true
    try {
      await threadService.follow(tab.value.chatType, tab.value.threadId)
      followed.value = true
    } catch (error) {
      toast.error((error as Error)?.message || '关注失败')
    } finally {
      followLoading.value = false
    }
  }
  const doUnfollow = async () => {
    if (!tab.value) return
    followLoading.value = true
    try {
      await threadService.unfollow(tab.value.chatType, tab.value.threadId)
      followed.value = false
      // 取关后从「新回复」悬停列表移除（若存在未打开条目）
      secondaryPanelStore.clearFollowedUnread(tab.value.chatType, tab.value.threadId)
    } catch (error) {
      toast.error((error as Error)?.message || '取消关注失败')
    } finally {
      followLoading.value = false
    }
  }

  // ============ 撤回 / 重编 ============
  const recallPeer = () => root.value?.to
  const { canRecall, recall: doRecall } = useMessageRecall()
  /** 撤回：根消息未加载时补加载（撤回请求需要会话对方信息 root.to） */
  const recallMessage = async (message: Message) => {
    if (!canRecall(message)) return
    if (!root.value) {
      await loadRootMessage()
    }
    if (!root.value) return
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
  /** 回复：聚焦本面板输入框 */
  const handleItemReply = (_message: Message) => {
    focusInput()
  }

  // ============ 转发 / 灯箱 ============
  const { showForwardDialog, handleForward, handleForwardConfirm } = useMessageForward({
    currentUser: recallPeer,
    memberNameMap: () => memberNameMap.value,
    // 转发回当前会话：thread 无需本地展示（回复流不就地插入转发）
  })
  const {
    showLightbox,
    lightboxImages,
    lightboxIndex,
    openLightboxBySegment,
    openEditorFromLightbox,
  } = useLightbox({
    getMessages: () => [...(root.value ? [root.value] : []), ...list.value],
    onEdit: (url, fileName) => chatInputAreaRef.value?.openEditor(url, fileName),
  })

  // ============ 分页（thread：通常只向更早；搜索定位到中间后可按需向更新方向加载） ============
  const loadOlderMessages = async () => {
    if (isLoadingOlder.value || !hasMoreOlder.value) return
    if (!tab.value) return
    const anchorId = getOldestPersistedId()
    isLoadingOlder.value = true
    try {
      const olderMessages = await messageService.getThreadReplies({
        uid: '',
        type: tab.value.chatType,
        rootId: tab.value.threadId,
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
    if (isLoadingNewer.value || !hasMoreNewer.value || !tab.value) return
    const anchorId = getNewestPersistedId()
    if (!anchorId) return
    isLoadingNewer.value = true
    try {
      const newerMessages = await messageService.getThreadReplies({
        uid: '',
        type: tab.value.chatType,
        rootId: tab.value.threadId,
        anchorId,
        forward: true,
        limit: PAGE_SIZE,
      })
      if (newerMessages.length < PAGE_SIZE) {
        hasMoreNewer.value = false
      }
      if (newerMessages.length > 0) {
        const existingIds = new Set(list.value.map((m) => m.id))
        const uniqueMessages = newerMessages.filter((m) => !existingIds.has(m.id))
        list.value = [...list.value, ...uniqueMessages]
        appendMessages(uniqueMessages)
        await nextTick()
      }
    } catch (error: any) {
      toast.error(error?.message || '加载更新消息失败')
    } finally {
      isLoadingNewer.value = false
    }
  }

  // ============ 发送回复 ============
  const clearInput = () => {
    messageInput.value = ''
    chatInputAreaRef.value?.clearContent()
    scrollBottom()
  }

  const sendSegments = async (segments: MessageSegment[]): Promise<boolean> => {
    const to = root.value?.to
    if (!to || !loginUser.value || segments.length === 0) {
      throw new Error('当前消息列不可发送')
    }
    const message: Message = {
      id: 0,
      uid: toolService.getUuid(),
      from: loginUser.value,
      to,
      content: segments,
      timestamp: Date.now(),
      sendStatus: SendStatus.SENDING,
      threadId: root.value!.id,
      broadcast: broadcastReply.value,
    }
    list.value.push(message)
    appendMessage(message)
    try {
      await websocketStore.sendMessage(message)
      followed.value = true
      return true
    } catch (error) {
      message.sendStatus = SendStatus.SEND_FAIL
      updateMessage(message)
      throw error
    }
  }

  const handleSend = async () => {
    // 根消息尚未加载（初次打开未翻到最顶部）→ 发送前补加载（兼做懒校验，失败已自动关 Tab）
    if (!root.value) {
      await loadRootMessage()
    }
    if (rootRecalled.value) {
      toast.error('根消息已撤回，无法回复')
      return
    }
    const to = root.value?.to
    if (!to) return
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

  /** 用户头像变更（如机器人头像）：就地更新消息列内该用户的全部消息/根消息头像 */
  const applyUserAvatarUpdate = (userUid: string, avatar: string) => {
    if (root.value && root.value.from.uid === userUid && root.value.from.avatar !== avatar) {
      root.value.from.avatar = avatar
    }
    let changedReply: Message | null = null
    for (const m of list.value) {
      if (m.from.uid === userUid && m.from.avatar !== avatar) {
        m.from.avatar = avatar
        changedReply = m
      }
    }
    if (changedReply) notifyChange(changedReply)
  }

  // ============ WebSocket（只处理本消息列的回复） ============
  const handleThreadMessage = (type: string, message: Message) => {
    if (type !== 'message') return
    if (!tab.value) return

    if (message.to.type !== tab.value.chatType) return
    if (message.status === MessageStatus.RECALLED) {
      if (root.value && root.value.id === message.id) {
        root.value.status = MessageStatus.RECALLED
        if (tab.value) {
          secondaryPanelStore.setTabTitle(
            tab.value.key,
            tab.value.title,
            buildThreadTitleSuffix(root.value.content ?? [], root.value.status)
          )
        }
      }
      const existing = list.value.find((m) => m.id === message.id)
      if (existing) {
        existing.status = MessageStatus.RECALLED
        notifyChange(existing)
      }
      return
    }
    // 只处理本消息列的回复
    if (message.threadId !== tab.value.threadId || message.to.type !== tab.value.chatType) {
      return
    }
    // 被回复、被@时关注按钮变化
    if (message.follow) {
      followed.value = true
    }
    const existing = list.value.find((m) => m.uid === message.uid)
    if (existing) {
      existing.id = message.id
      existing.timestamp = message.timestamp
      existing.content = message.content
      existing.sendStatus = SendStatus.SEND_SUCCESS
      updateMessage(existing)
      scrollIfNearBottom(false)
    } else {
      list.value.push(message)
      appendMessage(message)
      scrollIfNearBottom()
    }
    // 自己发送的回显：乐观占位已在本地，仅回填 id/状态——不计未读、不推已读
    if (message.from.uid === loginUser.value?.uid) {
      return
    }
    if (watching.value) {
      markThreadRead()
    } else {
      // 未在看（未激活 / 激活但面板无焦点）：点亮红点提醒
      secondaryPanelStore.markUnread(tab.value.key)
    }
  }

  // ============ 输入框聚焦消费 ============
  const consumeFocusIfTargeted = () => {
    const pending = secondaryPanelStore.pendingFocusInput
    if (pending && tab.value && pending === tab.value.key && isTabActive.value) {
      secondaryPanelStore.consumeFocusInput()
      focusInputAfterPanelOpen()
    }
  }

  // ============ 本 mode watcher / 生命周期 ============
  // 消息列 Tab 可能在面板内 v-show 切换：切走前保留滚动位置，切回后按原位置/贴底恢复
  const preserveThreadScroll = () => messageListRef.value?.captureScroll?.()
  const restoreThreadScroll = () => messageListRef.value?.restoreScroll?.()

  watch(isTabActive, (active) => {
    if (!active) {
      preserveThreadScroll()
      messageListRef.value?.cancelInitialBottomPin?.()
      return
    }
    if (secondaryPanelStore.isOpen) {
      nextTick(restoreThreadScroll)
    }
  })

  // 面板收起只压裁剪壳宽度并隐藏可见性，不会改变激活 Tab 的滚动位置；
  // 仅在隐藏期间停掉首开贴底观察，避免继续做不可见的滚动
  watch(
    () => secondaryPanelStore.isOpen,
    (open) => {
      if (!open && isTabActive.value) {
        messageListRef.value?.cancelInitialBottomPin?.()
      }
    }
  )

  // 进入「正在看」时推进已读（覆盖 切 Tab 激活、面板失焦后重新点击面板 两种时机）
  watch(watching, (now) => {
    if (now) {
      markThreadRead()
    }
  })
  // 聚焦请求指向本 Tab 且本 Tab 激活时消费
  watch(() => secondaryPanelStore.pendingFocusInput, consumeFocusIfTargeted)
  // 已打开的 Tab 收到新的搜索定位请求：重新按目标回复加载窗口
  watch(targetMessageId, (id, previous) => {
    if (id && id !== previous) {
      loadTargetReplies()
    }
  })

  let unsubscribeWs: (() => void) | null = null
  onMounted(() => {
    unsubscribeWs = websocketStore.subscribe((type, data) => {
      if (type === 'message') {
        handleThreadMessage(type, data as Message)
      } else if (type === 'event') {
        if (data.eventType === UserEventTypeEnum.MESSAGE_REACTION) {
          /** WS 事件：表情反应（消息列回复/根消息的反应变更） */
          applyReactionEvent(data)
        } else if (data.eventType === UserEventTypeEnum.RECALL_FAILED) {
          toast.error(data.message || '撤回失败')
        } else if (data.eventType === UserEventTypeEnum.USER_AVATAR_UPDATED) {
          applyUserAvatarUpdate(data.userUid, data.avatar)
        } else if (data.eventType === UserEventTypeEnum.SEND_FAILED) {
          const pending = list.value.find(
            (message) => message.uid === data.uid && message.sendStatus === SendStatus.SENDING
          )
          if (pending) {
            pending.sendStatus = SendStatus.SEND_FAIL
            updateMessage(pending)
            toast.error(data.message || '消息发送失败')
          }
        }
      }
    })
    // 记录本次挂载是否处于激活态：决定回复加载完成后是否推进已读游标（打开即读）
    mountedActivated = isTabActive.value
    if (mountedActivated && !targetMessageId.value) {
      messageListRef.value?.startInitialBottomPin?.()
    }
    loadFollowStatus()
    loadReplies()
    loadRootMessage()
    // 新挂载的 Tab：openThread({focus:true}) 的聚焦请求可能发生在挂载之前（watch 不触发），这里补一次消费
    consumeFocusIfTargeted()
  })
  onUnmounted(() => {
    if (unsubscribeWs) {
      unsubscribeWs()
      unsubscribeWs = null
    }
  })

  // ── 分组打包：把扁平状态按「子组件关注面」归成 5 组（见 SessionCtxCommon），
  //    壳只解构这几组再整体下发给 MessageList/ChatInputArea/弹窗。reactive() 打包
  //    ref/computed ⇒ 壳/子组件读组内成员即得解包值且保持响应性（无需逐字段中转）。
  //    消息列无公告：handleAnnouncementClick 走空操作（类型上保持一致）。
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
    doneImmediate: true,
    topDoneText: '消息列开始',
    showThreadInfo: false,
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
    handleAnnouncementClick: () => {},
    toggleReaction,
  })
  const composer = reactive({
    draftKey: computed(() => (tab.value ? `${tab.value.chatType}:${tab.value.threadId}` : '')),
    chatType,
    disabled: rootRecalled,
    mentionUsers: computed(() => (isGroup.value ? groupUsers.value : [])),
    placeholder: computed(() => (rootRecalled.value ? '根消息已撤回，无法回复' : '输入回复')),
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
    headerTitle,
    followed,
    followLoading,
    handleFollowToggle,
    doUnfollow,
  }
}
