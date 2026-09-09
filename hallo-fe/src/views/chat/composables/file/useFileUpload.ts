import { MessageSegmentType } from '@/enums/messageEnum'
import fileService from '@/services/fileService'
import type { FileUploadResult, PendingFile } from '@/types/file'
import type { FileSegment, ImageSegment } from '@/types/message'
import { isImage } from '@/utils/fileUtil'
import { ref } from 'vue'

/**
 * 上传态 + 单文件上传。附件栏已移除：编辑器里的行内 图片/文件 发送时由发送管线
 * （composeSendContent）逐项调用 uploadSingleFile 先上传，再统一折入 markdown。
 */
export function useFileUpload() {
  const uploading = ref(false)
  const uploadProgress = ref(0)

  // 上传单个待发送文件（返回 segment，url 由服务端直接返回）
  const uploadSingleFile = async (pendingFile: PendingFile): Promise<FileUploadResult> => {
    const result = await fileService.upload(pendingFile.file, (percent) => {
      uploadProgress.value = percent
    })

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

  return {
    uploading,
    uploadProgress,
    uploadSingleFile,
  }
}
