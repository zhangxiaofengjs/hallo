const escapeHtml = (value: string) =>
  value.replace(
    /[&<>"']/g,
    (char) =>
      ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' })[char] as string
  )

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

/** 拉取远程图片并转成 PNG Blob（剪贴板图片写入用） */
export const fetchClipboardImage = async (url: string): Promise<Blob> => {
  const response = await fetch(url)
  if (!response.ok) throw new Error('图片获取失败')
  const blob = await response.blob()
  if (!blob.type.startsWith('image/')) throw new Error('消息内容不是图片')
  return imageBlobToPng(blob)
}

/** Blob → data URL（富文本剪贴板内嵌图片用） */
export const blobToDataUrl = (blob: Blob) =>
  new Promise<string>((resolve, reject) => {
    const reader = new FileReader()
    reader.onload = () => resolve(String(reader.result || ''))
    reader.onerror = () => reject(new Error('图片读取失败'))
    reader.readAsDataURL(blob)
  })

/** 写入图片剪贴板（平台不支持时返回 false） */
export const writeClipboardImage = async (image: Blob | Promise<Blob>): Promise<boolean> => {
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

/** 写入 HTML + 纯文本剪贴板（Clipboard API 不可用时回退到选区复制） */
export const writeClipboard = async (
  html: string | Promise<string>,
  text: string
): Promise<boolean> => {
  if (navigator.clipboard?.write && typeof ClipboardItem !== 'undefined') {
    try {
      const data: Record<string, Blob | PromiseLike<string | Blob>> = {
        'text/html': Promise.resolve(html).then(
          (value) => new Blob([value], { type: 'text/html' })
        ),
        'text/plain': new Blob([text], { type: 'text/plain' }),
      }
      await navigator.clipboard.write([new ClipboardItem(data)])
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

/** 写入纯文本剪贴板 */
export function writeClipboardText(text: string): Promise<boolean> {
  const html = escapeHtml(text).replace(/\n/g, '<br>')
  return writeClipboard(html, text)
}
