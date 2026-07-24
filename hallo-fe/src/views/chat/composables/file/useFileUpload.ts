import { ref, computed, nextTick, onUnmounted } from 'vue'
import type { User } from '@/types/user'
import type { Message, FileAttachment } from '@/types/message'
import { MessageType, SendStatus } from '@/enums/messageEnum'
import fileService from '@/services/fileService'
import toolService from '@/utils/toolUtil'
import { isImage } from '@/utils/fileUtil'
import { useToast } from '@/composables/useToast'

export interface PendingFile {
  file: File
  previewUrl: string
}

/** 解析 content JSON 为 FileAttachment（保证所有字段有默认值） */
export function parseAttachment(content: string): FileAttachment {
  try {
    const parsed = JSON.parse(content) as Partial<FileAttachment>
    return {
      fileUid: parsed.fileUid || '',
      url: parsed.url || '',
      fileName: parsed.fileName || 'unknown',
      fileSize: parsed.fileSize || 0,
      mimeType: parsed.mimeType || 'application/octet-stream',
    }
  } catch {
    return {
      fileUid: '',
      url: '',
      fileName: 'unknown',
      fileSize: 0,
      mimeType: 'application/octet-stream',
    }
  }
}

/** 解析消息附件：优先用服务端填充的 file，回退到 content 解析，无效时返回 null */
export function resolveAttachment(message: Message): FileAttachment | null {
  const file = message.file
  if (file && file.url) return file
  const parsed = parseAttachment(message.content)
  if (parsed.url) return parsed
  return null
}

export function useFileUpload(
  getUser: () => User | undefined,
  getLoginUser: () => User | undefined,
  options?: {
    focusInput?: () => void
  },
) {
  const toast = useToast()
  const fileInputRef = ref<HTMLInputElement>()
  const MAX_FILES_PER_SEND = 5

  // 每个联系人维护独立的待发送文件列表
  const pendingFilesMap = ref<Record<string, PendingFile[]>>({})
  const pendingFiles = computed<PendingFile[]>({
    get: () => {
      const uid = getUser()?.uid
      if (!uid) return []
      if (!pendingFilesMap.value[uid]) {
        pendingFilesMap.value[uid] = []
      }
      return pendingFilesMap.value[uid]
    },
    set: (value: PendingFile[]) => {
      const u = getUser()
      if (u?.uid) {
        pendingFilesMap.value[u.uid] = value
      }
    },
  })

  const uploading = ref(false)
  const uploadProgress = ref(0)

  // 触发文件选择
  const triggerFileInput = () => {
    fileInputRef.value?.click()
  }

  // 添加待发送文件
  const addPendingFiles = (files: FileList | File[]) => {
    const available = MAX_FILES_PER_SEND - pendingFiles.value.length
    if (available <= 0) {
      toast.info(`一次最多发送 ${MAX_FILES_PER_SEND} 个文件`)
      return
    }
    const toAdd = Math.min(files.length, available)
    if (toAdd < files.length) {
      toast.info(`一次最多发送 ${MAX_FILES_PER_SEND} 个文件，已添加 ${toAdd} 个`)
    }
    for (let i = 0; i < toAdd; i++) {
      const file = files[i]
      const previewUrl = isImage(file.type) ? URL.createObjectURL(file) : ''
      pendingFiles.value.push({ file, previewUrl })
    }
    // 添加文件后聚焦输入框
    if (toAdd > 0) {
      nextTick(() => options?.focusInput?.())
    }
  }

  // 移除待发送文件
  const removePendingFile = (index: number) => {
    const pf = pendingFiles.value[index]
    if (pf && pf.previewUrl) {
      URL.revokeObjectURL(pf.previewUrl)
    }
    pendingFiles.value.splice(index, 1)
  }

  // 文件选择后加入待发送列表
  const handleFileSelected = (event: Event) => {
    const input = event.target as HTMLInputElement
    const files = input.files
    if (!files || files.length === 0) return
    addPendingFiles(files)
    input.value = ''
  }

  // 粘贴事件处理（文件加入待发送列表）
  const handlePaste = (event: ClipboardEvent) => {
    const items = event.clipboardData?.items
    if (!items) return
    for (let i = 0; i < items.length; i++) {
      const item = items[i]
      if (item.kind === 'file') {
        event.preventDefault()
        const file = item.getAsFile()
        if (file) {
          addPendingFiles([file])
        }
        return
      }
    }
  }

  // 拖拽状态
  const isDragover = ref(false)

  const handleDragOver = (event: DragEvent) => {
    event.preventDefault()
    event.stopPropagation()
    if (event.dataTransfer) {
      event.dataTransfer.dropEffect = 'copy'
    }
    isDragover.value = true
  }

  const handleDragLeave = (event: DragEvent) => {
    event.preventDefault()
    event.stopPropagation()
    const target = event.currentTarget as HTMLElement | null
    const related = event.relatedTarget as Node | null
    // 仅在真正离开容器时才关闭，避免子元素触发 dragleave 误关
    if (!target || !related || !target.contains(related)) {
      isDragover.value = false
    }
  }

  const handleDrop = (event: DragEvent) => {
    event.preventDefault()
    event.stopPropagation()
    isDragover.value = false

    const items = event.dataTransfer?.items
    if (!items || items.length === 0) return

    // 检查是否包含文件夹，文件夹不允许拖入发送
    for (let i = 0; i < items.length; i++) {
      const item = items[i]
      if (item.kind === 'file') {
        // webkitGetAsEntry 可区分文件和文件夹（Chrome/Edge/Safari）
        const entry = item.webkitGetAsEntry?.()
        if (entry && entry.isDirectory) {
          toast.info('不支持发送文件夹，请选择文件')
          return
        }
        // 降级处理（Firefox 等不支持 webkitGetAsEntry）：文件夹的 getAsFile 返回 null
        if (!entry && !item.getAsFile()) {
          toast.info('不支持发送文件夹，请选择文件')
          return
        }
      }
    }

    const files = event.dataTransfer?.files
    if (!files || files.length === 0) return
    addPendingFiles(files)
  }

  // 上传单个待发送文件（返回 Message，由调用方负责发送）
  const uploadSingleFile = async (pendingFile: PendingFile): Promise<Message> => {
    const attachment: FileAttachment = await fileService.upload(
      pendingFile.file,
      (percent) => {
        uploadProgress.value = percent
      },
    )

    const msgType = isImage(attachment.mimeType) ? MessageType.IMAGE : MessageType.FILE

    const message: Message = {
      id: 0,
      uid: toolService.getUuid(),
      from: getLoginUser()!,
      to: getUser()!,
      messageType: msgType,
      content: attachment.fileUid || '',
      file: attachment,
      timestamp: Date.now(),
      sendStatus: SendStatus.SENDING,
    }
    return message
  }

  // 清除已成功处理的文件（从后往前删除，释放 objectURL）
  const removeProcessedFiles = (indices: number[]) => {
    for (let i = indices.length - 1; i >= 0; i--) {
      const pf = pendingFiles.value[indices[i]]
      if (pf?.previewUrl) {
        URL.revokeObjectURL(pf.previewUrl)
      }
      pendingFiles.value.splice(indices[i], 1)
    }
  }

  // 组件卸载时清理所有 objectURL
  onUnmounted(() => {
    for (const uid of Object.keys(pendingFilesMap.value)) {
      for (const pf of pendingFilesMap.value[uid] || []) {
        if (pf.previewUrl) {
          URL.revokeObjectURL(pf.previewUrl)
        }
      }
    }
  })

  return {
    fileInputRef,
    pendingFiles,
    uploading,
    uploadProgress,
    isDragover,
    triggerFileInput,
    addPendingFiles,
    removePendingFile,
    handleFileSelected,
    handlePaste,
    handleDragOver,
    handleDragLeave,
    handleDrop,
    uploadSingleFile,
    removeProcessedFiles,
  }
}
