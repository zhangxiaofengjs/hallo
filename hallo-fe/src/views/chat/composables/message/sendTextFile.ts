import { MessageSegmentType } from '@/enums/messageEnum'
import type { FileUploadResult, PendingFile } from '@/types/file'
import type { MessageSegment } from '@/types/message'
import { toMarkdownSegments } from '@/views/chat/domain/segmentToMarkdown'
import type { Ref } from 'vue'

interface SendTextFileOptions {
  getText: () => string
  uploading: Ref<boolean>
  uploadProgress: Ref<number>
  uploadSingleFile: (file: PendingFile) => Promise<FileUploadResult>
  sendContent: (content: MessageSegment[]) => Promise<void>
  clearInput: () => void
  error: (message: string) => void
  success?: (message: string) => void
}

/** 将文本上传为 .txt 并发送；仅在上传、发送均成功后才清空输入区。 */
export async function sendTextAsFile(
  options: SendTextFileOptions,
  textOverride?: string
): Promise<boolean> {
  if (options.uploading.value) {
    options.error('文件正在上传，请稍候')
    return false
  }

  const text = (textOverride ?? options.getText()).replace(/\r\n?/g, '\n')
  if (!text.trim()) {
    options.error('没有可转换的文本')
    return false
  }

  options.uploading.value = true
  options.uploadProgress.value = 0
  try {
    const result = await options.uploadSingleFile({
      file: new File([text], '长文本.txt', { type: 'text/plain;charset=utf-8' }),
      previewUrl: '',
    })
    if (result.segment.type !== MessageSegmentType.FILE) {
      throw new Error('文本文件类型异常')
    }
    const content = toMarkdownSegments([result.segment])
    if (content.length === 0) {
      throw new Error('文本文件内容为空')
    }
    await options.sendContent(content)
    options.clearInput()
    options.success?.('长文本已转为文本文件发送')
    return true
  } catch (error) {
    const detail = error as {
      response?: { data?: { message?: string } }
      message?: string
    }
    options.error(detail?.response?.data?.message || detail?.message || '文本文件发送失败')
    return false
  } finally {
    options.uploading.value = false
    options.uploadProgress.value = 0
  }
}
