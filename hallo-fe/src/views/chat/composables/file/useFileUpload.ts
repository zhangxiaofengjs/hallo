import { useToast } from '@/composables/useToast'
import { MessageSegmentType } from '@/enums/messageEnum'
import fileService from '@/services/fileService'
import type { PendingFile } from '@/types/file'
import type { FileSegment, ImageSegment } from '@/types/message'
import type { User } from '@/types/user'
import { isImage } from '@/utils/fileUtil'
import { computed, nextTick, onUnmounted, ref } from 'vue'

/** 每次发送的附件上限（行内图片 + 附件文件 总数，发送时校验） */
export const MAX_FILES_PER_SEND = 5

/** 上传后包装的消息段结果 */
export interface FileUploadResult {
  segment: ImageSegment | FileSegment
}

export function useFileUpload(
  getUser: () => User | undefined,
  options?: {
    focusInput?: () => void
    /** 拖入的图片 → 行内插入（图文混排）；其余走附件栏 */
    onImageFiles?: (files: File[]) => void
  },
) {
  const toast = useToast()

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

  // 添加待发送文件
  const addPendingFiles = (files: FileList | File[]) => {
    // 图片 → 行内插入编辑器（图文混排）；其他文件 → 附件栏
    const all = Array.from(files)
    const images = all.filter((f) => isImage(f.type))
    const others = all.filter((f) => !isImage(f.type))
    if (images.length > 0) {
      options?.onImageFiles?.(images)
    }
    if (others.length === 0) return
    const available = MAX_FILES_PER_SEND - pendingFiles.value.length
    if (available <= 0) {
      toast.info(`一次最多发送 ${MAX_FILES_PER_SEND} 个文件`)
      return
    }
    const toAdd = Math.min(others.length, available)
    if (toAdd < others.length) {
      toast.info(`一次最多发送 ${MAX_FILES_PER_SEND} 个文件，已添加 ${toAdd} 个`)
    }
    for (let i = 0; i < toAdd; i++) {
      const file = others[i]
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

  // 上传单个待发送文件（返回 segment，url 由服务端发消息时补充）
  const uploadSingleFile = async (pendingFile: PendingFile): Promise<FileUploadResult> => {
    const result = await fileService.upload(
      pendingFile.file,
      (percent) => {
        uploadProgress.value = percent
      },
    )

    const isImageFile = isImage(result.mimeType)
    const segment: ImageSegment | FileSegment = {
      type: isImageFile ? MessageSegmentType.IMAGE : MessageSegmentType.FILE,
      fileUid: result.fileUid || '',
      fileName: pendingFile.file.name,
      fileSize: pendingFile.file.size,
      mimeType: result.mimeType || pendingFile.file.type,
      // 上传后服务端直接返回 url，立即用于显示，不需等服务端 STOMP 回执
      url: result.url || undefined,
    }

    return { segment }
  }

  // 清除已成功处理的文件（从后往前删除，图片 blob URL 延迟到 onUnmounted 统一清理）
  const removeProcessedFiles = (indices: number[]) => {
    for (let i = indices.length - 1; i >= 0; i--) {
      pendingFiles.value.splice(indices[i], 1)
    }
  }

  /**
   * 上传全部待发送文件 → 返回成功段的 image/file segments + 首个错误信息。
   * 部分失败时：成功段照常返回（失败文件已被移除，与调用方现状一致）；
   * 全部失败时返回空 segments + 错误信息，调用方据此中止发送。
   * uploading/progress 状态在这里统一管理，避免两个面板各自维护一套。
   */
  const uploadAllPending = async (): Promise<{
    segments: (ImageSegment | FileSegment)[]
    uploadError: string | null
  }> => {
    uploading.value = true
    uploadProgress.value = 0
    const processed: number[] = []
    const segments: (ImageSegment | FileSegment)[] = []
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
    return { segments, uploadError }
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
    pendingFiles,
    uploading,
    uploadProgress,
    addPendingFiles,
    removePendingFile,
    uploadSingleFile,
    uploadAllPending,
  }
}
