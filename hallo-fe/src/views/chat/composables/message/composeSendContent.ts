import { MessageSegmentType } from '@/enums/messageEnum'
import type { PendingFile } from '@/types/file'
import type {
  FileSegment,
  ImageSegment,
  MarkdownSegment,
  MessageSegment,
} from '@/types/message'
import { trimBoundaryWhitespace } from '@/utils/mentionUtil'
import { extractMarkdownMedia } from '@/utils/markdownMediaUtil'
import { toMarkdownSegments } from '@/views/chat/domain/segmentToMarkdown'
import { MAX_FILES_PER_SEND, type FileUploadResult } from '@/types/file'
import type { Ref } from 'vue'

const isLocalMediaUrl = (url: string) => url.startsWith('blob:') || url.startsWith('data:')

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
      (segment) =>
        segment.type === MessageSegmentType.MARKDOWN && segment.content.trim().length > 0
    )
  // 行内媒体段 = 行内图片 + 行内文件（编辑器内均只持 blob/真实 url 伪段，真实上传在发送时）
  const mediaSegments = inputSegments.filter(
    (s) => s.type === MessageSegmentType.IMAGE || s.type === MessageSegmentType.FILE
  ) as (ImageSegment | FileSegment)[]
  const hasMedia = mediaSegments.length > 0
  const markdownMediaRefs = inputSegments.flatMap((segment) =>
    segment.type === MessageSegmentType.MARKDOWN
      ? extractMarkdownMedia(segment.content).filter((ref) => isLocalMediaUrl(ref.url))
      : []
  )
  const hasMarkdownMedia = markdownMediaRefs.length > 0

  if (!hasText && !hasMedia && !hasMarkdownMedia) {
    return []
  }

  // 上限校验：行内 图片 + 文件 合计不能超过单条消息上限
  if (mediaSegments.length + markdownMediaRefs.length > MAX_FILES_PER_SEND) {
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
    seg: Pick<ImageSegment, 'url' | 'fileName' | 'mimeType'>
  ): Promise<ImageSegment | FileSegment | null> => {
    try {
      uploadProgress.value = 0
      const blob = await fetch(seg.url || '').then((r) => r.blob())
      const file = new File([blob], seg.fileName || 'file', {
        type: seg.mimeType || blob.type,
      })
      const uploaded = (await uploadSingleFile({ file, previewUrl: '' })).segment
      return uploaded.type === MessageSegmentType.IMAGE ||
        uploaded.type === MessageSegmentType.FILE
        ? uploaded
        : null
    } catch (e) {
      captureUploadError(e)
      return null
    }
  }

  const uploadMarkdownMedia = async (seg: MarkdownSegment): Promise<MarkdownSegment | null> => {
    const refs = extractMarkdownMedia(seg.content).filter((ref) => isLocalMediaUrl(ref.url))
    let content = seg.content

    for (const ref of refs.reverse()) {
      const uploaded = await uploadInlineMedia({
        url: ref.url,
        fileName: ref.fileName,
      })
      const url = uploaded?.url
      if (!url) return null

      const label = ref.fileName.replace(/([\\[\]])/g, '\\$1')
      const escapedUrl = url.replace(/([\\()])/g, '\\$1')
      const replacement = `${ref.image ? '!' : ''}[${label}](${escapedUrl})`
      content = content.slice(0, ref.start) + replacement + content.slice(ref.end)
    }

    return { ...seg, content }
  }

  if (hasMedia || hasMarkdownMedia) {
    uploading.value = true
    uploadProgress.value = 0
  }

  // 行内媒体先就地上传（编辑器内 blob/真实 url 预览 → 真实服务端 url），再对整段文本流归一。
  // 图片/文件都要折进 markdown 必须持有真实 url，故上传先于 toMarkdownSegments；
  // 保持与文字交错位置：按段顺序逐一替换 IMAGE/FILE 伪段。
  let serializableSegments = inputSegments
  if (hasMedia || hasMarkdownMedia) {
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
      } else if (
        seg.type === MessageSegmentType.MARKDOWN &&
        extractMarkdownMedia(seg.content).some((ref) => isLocalMediaUrl(ref.url))
      ) {
        uploadProgress.value = 0
        const uploaded = await uploadMarkdownMedia(seg)
        if (!uploaded) {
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
