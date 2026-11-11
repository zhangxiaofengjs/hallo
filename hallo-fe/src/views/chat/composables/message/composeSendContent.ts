import { MessageSegmentType } from '@/enums/messageEnum'
import type { PendingFile } from '@/types/file'
import type { FileSegment, ImageSegment, MessageSegment } from '@/types/message'
import { trimBoundaryWhitespace } from '@/utils/mentionUtil'
import { toMarkdownSegments } from '@/views/chat/domain/segmentToMarkdown'
import { MAX_FILES_PER_SEND, type FileUploadResult } from '@/types/file'
import type { Ref } from 'vue'

export interface ComposeSendContentParams {
  /** 从编辑器取出当前文档段（文档顺序：文本/@/行内 图片/文件 交错），发送前快照避免上传期间内容变化 */
  getSegments: () => MessageSegment[]
  /** 读取编辑器纯文本（TipTap JSON 草稿下判断是否有内容需直接读文本） */
  getText: () => string
  uploading: Ref<boolean>
  uploadProgress: Ref<number>
  uploadSingleFile: (pendingFile: PendingFile) => Promise<FileUploadResult>
  error: (message: string) => void
}

export async function composeSendContent(
  params: ComposeSendContentParams
): Promise<MessageSegment[]> {
  const { getSegments, getText, error } = params
  // 发送前先从编辑器取出段（文档顺序：文本/@/行内 图片/文件 交错），避免上传期间编辑内容变化
  const inputSegments = getSegments()
  // modelValue 现在是 TipTap JSON 草稿，判断是否有内容需直接读编辑器文本
  const rawText = getText()
  const hasText =
    rawText.trim().length > 0 ||
    inputSegments.some(
      (segment) => segment.type === MessageSegmentType.MARKDOWN && segment.content.trim().length > 0
    )
  // 行内媒体段 = 行内图片 + 行内文件（编辑器内均只持 blob/真实 url 伪段，真实上传在发送时）
  const mediaSegments = inputSegments.filter(
    (s) => s.type === MessageSegmentType.IMAGE || s.type === MessageSegmentType.FILE
  ) as (ImageSegment | FileSegment)[]
  const hasMedia = mediaSegments.length > 0
  // 引用段本身即为有效内容（只引用、不输入文字也可发送）
  const hasQuote = inputSegments.some((segment) => segment.type === MessageSegmentType.QUOTE)

  if (!hasText && !hasMedia && !hasQuote) {
    return []
  }

  // 上限校验：行内 图片 + 文件 合计不能超过单条消息上限
  if (mediaSegments.length > MAX_FILES_PER_SEND) {
    error(`一次最多发送 ${MAX_FILES_PER_SEND} 个文件`)
    return []
  }

  const { uploading, uploadProgress, uploadSingleFile } = params
  const segments: MessageSegment[] = []

  let uploadError: string | null = null
  const captureUploadError = (e: unknown) => {
    // 提取后端返回的具体错误信息
    const err = e as { response?: { data?: { message?: string } }; message?: string }
    uploadError = err?.response?.data?.message || err?.message || null
  }

  // 还原行内媒体段为 File 上传（编辑器内只持有 blob/真实 url 预览，真实上传发生在发送时）
  const uploadInlineMedia = async (
    seg: Pick<ImageSegment, 'url' | 'fileName' | 'mimeType' | 'block'>
  ): Promise<ImageSegment | FileSegment | null> => {
    try {
      uploadProgress.value = 0
      const blob = await fetch(seg.url || '').then((r) => r.blob())
      const file = new File([blob], seg.fileName || 'file', {
        type: seg.mimeType || blob.type,
      })
      const uploaded = (await uploadSingleFile({ file, previewUrl: '' })).segment
      return uploaded.type === MessageSegmentType.IMAGE || uploaded.type === MessageSegmentType.FILE
        ? { ...uploaded, block: seg.block }
        : null
    } catch (e) {
      captureUploadError(e)
      return null
    }
  }

  if (hasMedia) {
    uploading.value = true
    uploadProgress.value = 0
  }

  // 行内媒体先就地上传（编辑器内 blob/真实 url 预览 → 真实服务端 url），再对整段文本流归一。
  // 保持与文字交错位置：按段顺序逐一替换 IMAGE/FILE 伪段。
  let serializableSegments = inputSegments
  if (hasMedia) {
    serializableSegments = []
    for (const seg of inputSegments) {
      if (seg.type === MessageSegmentType.IMAGE || seg.type === MessageSegmentType.FILE) {
        uploadProgress.value = 0
        const uploaded = await uploadInlineMedia(seg as ImageSegment | FileSegment)
        if (!uploaded) {
          // 任一行内媒体上传失败则整条不发送，编辑器内容保留可重试
          error(uploadError || '文件上传失败，请重试')
          uploading.value = false
          uploadProgress.value = 0
          return []
        }
        serializableSegments.push(uploaded)
      } else {
        serializableSegments.push(seg)
      }
    }
  }

  // 文本/链接/（已上传）行内 图片/文件 并入 markdown 段；@ 仍留节点
  const orderedSegments = toMarkdownSegments(trimBoundaryWhitespace(serializableSegments))
  segments.push(...orderedSegments)

  uploading.value = false
  uploadProgress.value = 0
  return segments
}
