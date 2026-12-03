import { useToast } from '@/composables/useToast'
import { MessageSegmentType } from '@/enums/messageEnum'
import type { Message, MessageSegment } from '@/types/message'
import { COPY_TEXT_OPTIONS, getSegmentAsHtml, getSegmentAsText } from '@/utils/messageTextUtil'
import {
  blobToDataUrl,
  fetchClipboardImage,
  writeClipboard,
  writeClipboardImage,
} from '@/utils/copyUtil'

/** 消息复制：整条消息写入剪贴板（富文本 + 纯文本），按结果提示 */
export function useMessageCopy() {
  const toast = useToast()

  const copyMessage = async (message: Message) => {
    const copied = await copyMessageToClipboard(message)
    if (copied === null) return
    if (copied) {
      toast.success('已复制')
    } else {
      toast.error('复制失败，请手动复制')
    }
  }

  return { copyMessage }
}

// ============ 剪贴板写入 ============

const getCopyHtml = (segments: MessageSegment[], imageDataUrl?: string): string => {
  const container = document.createElement('div')
  container.innerHTML = segments.map(getSegmentAsHtml).filter(Boolean).join('')
  container.querySelectorAll('.markdown-code-header').forEach((node) => node.remove())

  if (imageDataUrl) {
    const image = container.querySelector('img')
    if (image) {
      image.setAttribute('src', imageDataUrl)
      const wrapper = document.createElement('span')
      wrapper.setAttribute('data-type', 'inline-image')
      wrapper.setAttribute('src', imageDataUrl)
      wrapper.setAttribute('fileName', image.getAttribute('alt') || 'image.png')
      wrapper.setAttribute('mimeType', 'image/png')
      image.replaceWith(wrapper)
      wrapper.appendChild(image)
    }
  }
  return container.innerHTML
}

/** 消息复制：无内容返回 null，成功/失败返回 boolean */
async function copyMessageToClipboard(message: Message): Promise<boolean | null> {
  // 文件段暂不支持复制
  const segments = message.content.filter((segment) => segment.type !== MessageSegmentType.FILE)

  // 1. 纯图片：直接写图片剪贴板（不需要再算文本）
  const imagesOnly =
    segments.length > 0 && segments.every((segment) => segment.type === MessageSegmentType.IMAGE)
  if (imagesOnly) {
    const first = segments[0]
    const imageUrl = first?.type === MessageSegmentType.IMAGE ? first.url : undefined
    if (!imageUrl) return null
    const image = await fetchImageBlob(imageUrl)
    return image ? writeClipboardImage(image) : false
  }

  const text = getSegmentAsText(segments, COPY_TEXT_OPTIONS)

  let imageUrl: string | null = null
  for (const segment of segments) {
    if (segment.type === MessageSegmentType.IMAGE && segment.url) {
      imageUrl = segment.url
      break
    }
  }

  // 2. 无图片：纯文本 / 富文本；没有文字则什么也不复制
  if (!imageUrl) {
    if (!text.trim()) return null
    return writeClipboard(getCopyHtml(segments), text)
  }

  // 3. 图文：文字 + 内嵌图片写入富文本剪贴板
  const imageDataUrl = await fetchImageDataUrl(imageUrl)
  return writeClipboard(getCopyHtml(segments, imageDataUrl), text)
}

/** 拉取图片并转 PNG；失败返回 null */
async function fetchImageBlob(url: string): Promise<Blob | null> {
  try {
    return await fetchClipboardImage(url)
  } catch {
    return null
  }
}

/** 图片转 data URL；失败返回 undefined（退化为只复制文字） */
async function fetchImageDataUrl(url: string): Promise<string | undefined> {
  const image = await fetchImageBlob(url)
  if (!image) return undefined
  try {
    return await blobToDataUrl(image)
  } catch {
    return undefined
  }
}
