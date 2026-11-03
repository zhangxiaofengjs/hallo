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
import { segmentsToEditableMarkdown } from '@/views/chat/domain/segmentsToEditableMarkdown'
import type { ChatInputAreaLike, SessionComposer } from '@/views/chat/types/session'
import { storeToRefs } from 'pinia'
import type { ComputedRef, Ref, WritableComputedRef } from 'vue'
import { computed, nextTick, reactive, ref } from 'vue'

interface SessionSendTarget {
  to: User
  threadId?: number
  broadcast?: boolean
}

interface UseSessionComposerOptions {
  draftKey: ComputedRef<string>
  chatType: ComputedRef<SessionComposer['chatType']>
  disabled: ComputedRef<boolean>
  mentionUsers: ComputedRef<User[]>
  memberNameMap: ComputedRef<Record<string, string>>
  placeholder: ComputedRef<string>
  chatInputAreaRef: Ref<ChatInputAreaLike | undefined>
  prepareSend: () => Promise<SessionSendTarget | null>
  appendMessage: (message: Message) => void
  markSendFailed: (message: Message) => void
  scrollBottom: () => void
  canAddFiles?: () => boolean
  onFileAddRejected?: () => void
  onSent?: () => void
}

interface UseSessionComposerResult {
  composer: SessionComposer
  messageInput: WritableComputedRef<string>
  broadcastReply: WritableComputedRef<boolean>
  reEditMessage: (message: Message) => Promise<void>
}

/** 主会话与消息列共用的草稿、附件和发送流程。 */
export function useSessionComposer(options: UseSessionComposerOptions): UseSessionComposerResult {
  const toast = useToast()
  const chatDraftStore = useChatDraftStore()
  const websocketStore = useWebSocketStore()
  const { user: loginUser } = storeToRefs(useLoginUserStore())
  const { uploading, uploadProgress, uploadSingleFile } = useFileUpload()
  const messageInputs = ref<Record<string, string>>({})
  const broadcastReplies = ref<Record<string, boolean>>({})

  const messageInput = computed({
    get: () => (options.draftKey.value ? messageInputs.value[options.draftKey.value] || '' : ''),
    set: (value: string) => {
      const key = options.draftKey.value
      if (key) {
        messageInputs.value[key] = value
        chatDraftStore.setDraft(key, value)
      }
    },
  })
  const broadcastReply = computed({
    get: () =>
      options.draftKey.value ? (broadcastReplies.value[options.draftKey.value] ?? false) : false,
    set: (value: boolean) => {
      if (options.draftKey.value) broadcastReplies.value[options.draftKey.value] = value
    },
  })

  const clearInput = (key = options.draftKey.value) => {
    if (key) {
      messageInputs.value[key] = ''
      chatDraftStore.clearDraft(key)
    }
    if (key && key !== options.draftKey.value) return
    options.chatInputAreaRef.value?.clearContent()
    options.scrollBottom()
  }

  const resolveTarget = async (): Promise<SessionSendTarget | null> => {
    try {
      return await options.prepareSend()
    } catch (error) {
      toast.error(error instanceof Error ? error.message : '当前会话不可发送')
      return null
    }
  }

  const sendContent = async (target: SessionSendTarget, content: MessageSegment[]) => {
    if (!loginUser.value || content.length === 0) {
      throw new Error('当前会话不可发送')
    }
    const message: Message = {
      id: 0,
      uid: toolService.getUuid(),
      from: loginUser.value,
      to: target.to,
      content,
      timestamp: Date.now(),
      sendStatus: SendStatus.SENDING,
      ...(target.threadId != null
        ? { threadId: target.threadId, broadcast: target.broadcast }
        : {}),
    }
    options.appendMessage(message)
    try {
      await websocketStore.sendMessage(message)
      options.onSent?.()
    } catch (error) {
      message.sendStatus = SendStatus.SEND_FAIL
      options.markSendFailed(message)
      throw error
    }
  }

  const send = async () => {
    const draftKey = options.draftKey.value
    const target = await resolveTarget()
    if (!target) return
    const content = await composeSendContent({
      getSegments: () => options.chatInputAreaRef.value?.getSegments() ?? [],
      getText: () => options.chatInputAreaRef.value?.getText() ?? '',
      uploading,
      uploadProgress,
      uploadSingleFile,
      error: (message) => toast.error(message),
    })
    if (content.length === 0) return
    try {
      await sendContent(target, content)
      clearInput(draftKey)
    } catch (error) {
      toast.error(error instanceof Error ? error.message : '消息发送失败')
    }
  }

  const sendTextFile = async (text?: string) => {
    const draftKey = options.draftKey.value
    const target = await resolveTarget()
    if (!target) return false
    return sendTextAsFile(
      {
        getText: () => options.chatInputAreaRef.value?.getText() ?? '',
        uploading,
        uploadProgress,
        uploadSingleFile,
        sendContent: (content) => sendContent(target, content),
        clearInput: () => clearInput(draftKey),
        error: (message) => toast.error(message),
        success: (message) => toast.success(message),
      },
      text
    )
  }

  const addPendingFiles = (files: FileList | File[]) => {
    if (options.canAddFiles?.() === false) {
      options.onFileAddRejected?.()
      return
    }
    const input = options.chatInputAreaRef.value
    if (!input) return
    for (const file of Array.from(files)) {
      if (isImage(file.type)) input.insertInlineImage(file)
      else input.insertInlineFile(file)
    }
  }

  const reEditMessage = async (message: Message) => {
    const input = options.chatInputAreaRef.value
    const editor = input?.editor
    if (editor) {
      const markdown = segmentsToEditableMarkdown(
        message.content ?? [],
        options.memberNameMap.value
      )
      if (markdown) {
        editor.commands.clearContent()
        editor.commands.setContent(markdown, { contentType: 'markdown' })
      }
    }
    await nextTick()
    input?.focusInput()
  }

  const composer = reactive({
    draftKey: computed(() => options.draftKey.value),
    chatType: computed(() => options.chatType.value),
    disabled: computed(() => options.disabled.value),
    mentionUsers: computed(() => options.mentionUsers.value),
    placeholder: computed(() => options.placeholder.value),
    uploading,
    uploadProgress,
    send,
    sendTextFile,
    addPendingFiles,
  })

  return { composer, messageInput, broadcastReply, reEditMessage }
}
