import { MessageSegmentType, MessageStatus } from '@/enums/messageEnum'
import type { Message, MessageSegment, TextSegment } from '@/types/message'
import { expandDisplaySegments, extractMarkdownMedia } from '@/utils/markdownMediaUtil'
import { renderMarkdown, renderMarkdownToPlainText } from '@/utils/markdownRenderer'

const escapeHtml = (value: string) =>
  value.replace(
    /[&<>"']/g,
    (char) =>
      ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' })[char] as string
  )

const textSegmentToMarkdown = (segment: TextSegment) => {
  if (!segment.marks?.length) return segment.content
  if (segment.marks.includes('code')) return `\`${segment.content}\``
  let text = segment.content
  for (const [mark, marker] of [
    ['underline', '++'],
    ['strike', '~~'],
    ['italic', '*'],
    ['bold', '**'],
  ] as const) {
    if (segment.marks.includes(mark)) text = `${marker}${text}${marker}`
  }
  return text
}

const segmentToCopyMarkdown = (segment: MessageSegment): string => {
  switch (segment.type) {
    case MessageSegmentType.MARKDOWN:
      return segment.content
    case MessageSegmentType.TEXT:
      return textSegmentToMarkdown(segment)
    case MessageSegmentType.CODE:
      return `\`\`\`${segment.language || ''}\n${segment.content}\n\`\`\``
    case MessageSegmentType.LINK:
      return `[${segment.content}](${segment.href})`
    case MessageSegmentType.MENTION:
      return `@${segment.nickname || segment.userUid}`
    case MessageSegmentType.MENTION_ALL:
      return '@所有人'
    case MessageSegmentType.IMAGE:
      return `[图片]${segment.fileName ? ` ${segment.fileName}` : ''}`
    case MessageSegmentType.FILE:
      return ''
    case MessageSegmentType.ANNOUNCEMENT:
      return `[公告]${segment.content ? ` ${segment.content}` : ''}`
    case MessageSegmentType.CHECKIN:
      return `[签到]${segment.title ? ` ${segment.title}` : ''}`
    case MessageSegmentType.NOTICE:
      return segment.content
  }
}

const segmentToCopyText = (segment: MessageSegment): string => {
  switch (segment.type) {
    case MessageSegmentType.MARKDOWN:
      return renderMarkdownToPlainText(segment.content)
    case MessageSegmentType.TEXT:
      return segment.content
    case MessageSegmentType.CODE:
      return segment.content
    case MessageSegmentType.LINK:
      return segment.href ? `${segment.content} (${segment.href})` : segment.content
    case MessageSegmentType.MENTION:
      return `@${segment.nickname || segment.userUid}`
    case MessageSegmentType.MENTION_ALL:
      return '@所有人'
    case MessageSegmentType.IMAGE:
      return `[图片]${segment.fileName ? ` ${segment.fileName}` : ''}`
    case MessageSegmentType.FILE:
      return ''
    case MessageSegmentType.ANNOUNCEMENT:
      return `[公告]${segment.content ? ` ${segment.content}` : ''}`
    case MessageSegmentType.CHECKIN:
      return `[签到]${segment.title ? ` ${segment.title}` : ''}`
    case MessageSegmentType.NOTICE:
      return segment.content
  }
}

const segmentToCopyHtml = (segment: MessageSegment): string => {
  switch (segment.type) {
    case MessageSegmentType.MARKDOWN:
      return renderMarkdown(segment.content)
    case MessageSegmentType.TEXT:
    case MessageSegmentType.CODE:
    case MessageSegmentType.LINK:
      return renderMarkdown(segmentToCopyMarkdown(segment))
    case MessageSegmentType.MENTION:
      return `<span>@${escapeHtml(segment.nickname || segment.userUid)}</span>`
    case MessageSegmentType.MENTION_ALL:
      return '<span>@所有人</span>'
    case MessageSegmentType.IMAGE:
      return segment.url
        ? `<img src="${escapeHtml(segment.url)}" alt="${escapeHtml(segment.fileName || '图片')}">`
        : `<p>${escapeHtml(segmentToCopyText(segment))}</p>`
    case MessageSegmentType.FILE:
      return ''
    case MessageSegmentType.ANNOUNCEMENT:
    case MessageSegmentType.CHECKIN:
    case MessageSegmentType.NOTICE:
      return `<p>${escapeHtml(segmentToCopyText(segment))}</p>`
  }
}

const getCopySegments = (message: Message | null) => {
  if (!message || message.status === MessageStatus.RECALLED) return []
  return expandDisplaySegments(message.content)
}

const hasUnsupportedFile = (message: Message | null) =>
  getCopySegments(message).some((segment) => segment.type === MessageSegmentType.FILE)

const getSupportedCopySegments = (message: Message | null) =>
  getCopySegments(message).filter((segment) => segment.type !== MessageSegmentType.FILE)

const getCopyText = (message: Message | null) => {
  return getSupportedCopySegments(message).map(segmentToCopyText).filter(Boolean).join('')
}

const getCopyTextWithoutImages = (message: Message) =>
  getSupportedCopySegments(message)
    .map((segment) => {
      if (segment.type === MessageSegmentType.IMAGE) return ''
      if (segment.type !== MessageSegmentType.MARKDOWN) return segmentToCopyText(segment)
      let content = segment.content
      const images = extractMarkdownMedia(content).filter((item) => item.image)
      for (const image of [...images].reverse()) {
        content = content.slice(0, image.start) + content.slice(image.end)
      }
      return renderMarkdownToPlainText(content)
    })
    .filter(Boolean)
    .join('')

const getCopyHtml = (message: Message, imageDataUrl?: string) => {
  const container = document.createElement('div')
  container.innerHTML = getSupportedCopySegments(message)
    .map(segmentToCopyHtml)
    .filter(Boolean)
    .join('')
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

const getFirstImageUrl = (message: Message | null): string | null => {
  for (const segment of getSupportedCopySegments(message)) {
    if (segment.type === MessageSegmentType.IMAGE && segment.url) {
      return segment.url
    }
    if (segment.type === MessageSegmentType.MARKDOWN) {
      const image = extractMarkdownMedia(segment.content).find((item) => item.image)
      if (image?.url) return image.url
    }
  }
  return null
}

const imageBlobToPng = async (blob: Blob): Promise<Blob> => {
  if (blob.type === 'image/png') return blob
  const image = await createImageBitmap(blob)
  const canvas = document.createElement('canvas')
  canvas.width = image.width
  canvas.height = image.height
  const context = canvas.getContext('2d')
  if (!context) {
    image.close()
    throw new Error('无法创建图片画布')
  }
  context.drawImage(image, 0, 0)
  image.close()
  return new Promise<Blob>((resolve, reject) => {
    canvas.toBlob((png) => {
      if (png) resolve(png)
      else reject(new Error('图片转换失败'))
    }, 'image/png')
  })
}

const fetchClipboardImage = async (url: string): Promise<Blob> => {
  const response = await fetch(url)
  if (!response.ok) throw new Error('图片获取失败')
  const blob = await response.blob()
  if (!blob.type.startsWith('image/')) throw new Error('消息内容不是图片')
  return imageBlobToPng(blob)
}

const blobToDataUrl = (blob: Blob) =>
  new Promise<string>((resolve, reject) => {
    const reader = new FileReader()
    reader.onload = () => resolve(String(reader.result || ''))
    reader.onerror = () => reject(new Error('图片读取失败'))
    reader.readAsDataURL(blob)
  })

const writeClipboardImage = async (image: Promise<Blob>): Promise<boolean> => {
  if (
    !navigator.clipboard?.write ||
    typeof ClipboardItem === 'undefined' ||
    typeof ClipboardItem.supports !== 'function' ||
    !ClipboardItem.supports('image/png')
  ) {
    return false
  }
  try {
    await navigator.clipboard.write([
      new ClipboardItem({
        'image/png': image,
      }),
    ])
    return true
  } catch {
    return false
  }
}

const writeClipboard = async (html: string | Promise<string>, text: string): Promise<boolean> => {
  if (navigator.clipboard?.write && typeof ClipboardItem !== 'undefined') {
    try {
      const data: Record<string, Blob | PromiseLike<string | Blob>> = {
        'text/html': Promise.resolve(html).then((value) => new Blob([value], { type: 'text/html' })),
        'text/plain': new Blob([text], { type: 'text/plain' }),
      }
      await navigator.clipboard.write([
        new ClipboardItem(data),
      ])
      return true
    } catch {
      // 权限或浏览器限制时继续使用选区复制
    }
  }

  const container = document.createElement('div')
  container.contentEditable = 'true'
  container.style.position = 'fixed'
  container.style.left = '-9999px'
  container.style.top = '-9999px'
  container.innerHTML = await html
  document.body.appendChild(container)

  const selection = window.getSelection()
  const range = document.createRange()
  range.selectNodeContents(container)
  selection?.removeAllRanges()
  selection?.addRange(range)

  let copied = false
  try {
    copied = document.execCommand('copy')
  } catch {
    copied = false
  }
  selection?.removeAllRanges()
  container.remove()
  return copied
}

export const canCopyMessage = (message: Message | null) =>
  getCopyText(message).trim().length > 0 ||
  Boolean(getFirstImageUrl(message)) ||
  hasUnsupportedFile(message)

export async function copyMessageToClipboard(
  message: Message
): Promise<{ copied: boolean; hasUnsupportedFile: boolean }> {
  const unsupportedFile = hasUnsupportedFile(message)
  const text = getCopyText(message)
  const imageUrl = getFirstImageUrl(message)
  if (!text.trim() && !imageUrl) return { copied: false, hasUnsupportedFile: unsupportedFile }
  if (imageUrl) {
    if (!getCopyTextWithoutImages(message).trim()) {
      return {
        copied: await writeClipboardImage(fetchClipboardImage(imageUrl)),
        hasUnsupportedFile: unsupportedFile,
      }
    }
    const image = fetchClipboardImage(imageUrl).catch(() => null)
    const html = image.then(async (blob) => {
      const imageDataUrl = blob ? await blobToDataUrl(blob) : undefined
      return getCopyHtml(message, imageDataUrl)
    })
    return {
      copied: await writeClipboard(html, text),
      hasUnsupportedFile: unsupportedFile,
    }
  }
  return {
    copied: await writeClipboard(getCopyHtml(message), text),
    hasUnsupportedFile: unsupportedFile,
  }
}

export function writeClipboardText(text: string): Promise<boolean> {
  const html = escapeHtml(text).replace(/\n/g, '<br>')
  return writeClipboard(html, text)
}
