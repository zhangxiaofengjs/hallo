import { useToast } from '@/composables/useToast'
import { SendStatus } from '@/enums/messageEnum'
import { useChatDraftStore } from '@/stores/chatDraftStore'
import { useLoginUserStore } from '@/stores/loginUserStore'
import { useWebSocketStore } from '@/stores/websocketStore'
import type { Message, MessageSegment } from '@/types/message'
import type { User } from '@/types/user'
import { isImage } from '@/utils/fileUtil'
import toolService from '@/utils/toolUtil'
import { useFileUpload } from '@/views/chat/composables/file/useFileUpload'
import { composeSendContent } from '@/views/chat/composables/message/composeSendContent'
import { sendTextAsFile } from '@/views/chat/composables/message/sendTextFile'
import type { MessageLoader } from '@/views/chat/composables/session/useMessageLoader'
import type { ChatInputComposer, ChatInputHandle } from '@/views/chat/types/session'
import { storeToRefs } from 'pinia'
import type { ComputedRef, Ref } from 'vue'
import { computed, reactive } from 'vue'

interface UseChatInputComposerOptions {
  chatType: ComputedRef<ChatInputComposer['chatType']>
  /** 消息列根消息 id（thread 模式）；主会话不传 */
  threadId?: number
  chatInputRef: Ref<ChatInputHandle | undefined>
  /** 发送目标：会话对方（main）或根消息的 to（thread）；为空表示当前不可发送 */
  getTargetUser: () => User | undefined
  /** 消息列表所有者：乐观占位直接追加进去 */
  messageLoader: MessageLoader
  canAddFiles?: () => boolean
  onFileAddRejected?: () => void
  onSent?: () => void
}

/** 主会话与消息列共用的草稿、附件和发送流程。 */
export function useChatInputComposer(options: UseChatInputComposerOptions): {
  composer: ChatInputComposer
} {
  const toast = useToast()
  const chatDraftStore = useChatDraftStore()
  const websocketStore = useWebSocketStore()
  const { user: loginUser } = storeToRefs(useLoginUserStore())
  const { uploading, uploadProgress, uploadSingleFile } = useFileUpload()

  /** 草稿键：消息列按 类型+根消息 id 区分（不同消息列不共享草稿）；主会话按会话对方 uid（与侧边栏草稿图标一致） */
  const draftKey = computed(() =>
    options.threadId != null
      ? `${options.chatType.value}:${options.threadId}`
      : (options.getTargetUser()?.uid ?? '')
  )

  const clearInput = (key = draftKey.value) => {
    if (key) chatDraftStore.clearDraft(key)
    if (key && key !== draftKey.value) return
    options.chatInputRef.value?.clear()
  }

  const resolveTarget = () => {
    const to = options.getTargetUser()
    if (!to) toast.error('当前会话不可发送')
    return to
  }

  const sendContent = async (to: User, content: MessageSegment[], broadcast: boolean) => {
    if (!loginUser.value || content.length === 0) {
      throw new Error('当前会话不可发送')
    }
    const message: Message = {
      id: 0,
      uid: toolService.getUuid(),
      from: loginUser.value,
      to,
      content,
      timestamp: Date.now(),
      sendStatus: SendStatus.SENDING,
      ...(options.threadId != null ? { threadId: options.threadId, broadcast } : {}),
    }
    options.messageLoader.append(message)
    try {
      await websocketStore.sendMessage(message)
      options.onSent?.()
    } catch (error) {
      message.sendStatus = SendStatus.SEND_FAIL
      throw error
    }
  }

  const send = async (broadcast: boolean) => {
    const key = draftKey.value
    const to = resolveTarget()
    if (!to) return
    const input = options.chatInputRef.value
    const content = await composeSendContent({
      segments: input?.getSegments() ?? [],
      text: input?.getText() ?? '',
      uploading,
      uploadProgress,
      uploadSingleFile,
      error: (message) => toast.error(message),
    })
    if (content.length === 0) return
    try {
      await sendContent(to, content, broadcast)
      clearInput(key)
    } catch (error) {
      toast.error(error instanceof Error ? error.message : '消息发送失败')
    }
  }

  const sendTextFile = async (text?: string, broadcast = false) => {
    const key = draftKey.value
    const to = resolveTarget()
    if (!to) return false
    return sendTextAsFile({
      text: text ?? options.chatInputRef.value?.getText() ?? '',
      uploading,
      uploadProgress,
      uploadSingleFile,
      sendContent: (content) => sendContent(to, content, broadcast),
      clearInput: () => clearInput(key),
      error: (message) => toast.error(message),
      success: (message) => toast.success(message),
    })
  }

  const addPendingFiles = (files: FileList | File[]) => {
    if (options.canAddFiles?.() === false) {
      options.onFileAddRejected?.()
      return
    }
    const input = options.chatInputRef.value
    if (!input) return
    for (const file of Array.from(files)) {
      if (isImage(file.type)) input.insertInlineImage(file)
      else input.insertInlineFile(file)
    }
  }

  const composer = reactive({
    draftKey,
    chatType: options.chatType,
    uploading,
    uploadProgress,
    send,
    sendTextFile,
    addPendingFiles,
  })

  return { composer }
}
