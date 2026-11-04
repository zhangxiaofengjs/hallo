/**
 * 文件下载工具
 *
 * 使用 fetch + Blob 方式下载：
 * - download 文件名 100% 生效（不受跨域限制）
 * - 支持携带鉴权 cookie/header
 * - 可扩展下载进度回调
 */

export interface DownloadOptions {
  /** 下载时显示的文件名 */
  fileName: string
  /** 下载进度回调 (0-100) */
  onProgress?: (percent: number) => void
  /** 下载失败时的回调 */
  onError?: (error: Error) => void
}

/**
 * 通过文件 UID 下载系统文件
 * @param fileUid - 文件 UID
 * @param options - 下载选项
 */
export async function downloadFile(
  fileUid: string,
  options: DownloadOptions
): Promise<void> {
  return downloadFileByUrl(`/file/${encodeURIComponent(fileUid)}`, options)
}

/** 通过完整 URL 下载外部文件 */
export async function downloadFileByUrl(
  url: string,
  options: DownloadOptions
): Promise<void> {
  const { fileName, onProgress, onError } = options

  try {
    const response = await fetch(url, { credentials: 'include' })

    if (!response.ok) {
      throw new Error(`下载失败 (${response.status})`)
    }

    // 如果有 Content-Length，用流式读取追踪进度；否则直接读取
    const contentLength = response.headers.get('Content-Length')
    if (contentLength && onProgress && response.body) {
      await downloadWithProgress(response, Number(contentLength), fileName, onProgress)
    } else {
      const blob = await response.blob()
      triggerDownload(blob, fileName)
    }
  } catch (error) {
    const err = error instanceof Error ? error : new Error('下载失败')
    onError?.(err)
    throw err
  }
}

/** 带进度追踪的流式下载 */
async function downloadWithProgress(
  response: Response,
  total: number,
  fileName: string,
  onProgress: (percent: number) => void
): Promise<void> {
  const reader = response.body!.getReader()
  const chunks: BlobPart[] = []
  let loaded = 0

  while (true) {
    const { done, value } = await reader.read()
    if (done) break

    chunks.push(value)
    loaded += value.length
    onProgress(Math.round((loaded * 100) / total))
  }

  const blob = new Blob(chunks)
  triggerDownload(blob, fileName)
}

/** 触发浏览器下载 */
function triggerDownload(blob: Blob, fileName: string): void {
  const blobUrl = URL.createObjectURL(blob)
  const a = document.createElement('a')
  a.href = blobUrl
  a.download = fileName
  document.body.appendChild(a)
  a.click()
  document.body.removeChild(a)
  // 延迟释放，确保浏览器已经开始下载
  setTimeout(() => URL.revokeObjectURL(blobUrl), 1000)
}
