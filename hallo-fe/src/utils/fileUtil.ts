/**
 * 文件通用工具 —— 纯函数，零项目依赖
 */

/** 文件大小格式化 */
export function formatFileSize(bytes: number): string {
  if (bytes < 1024) return bytes + ' B'
  if (bytes < 1024 * 1024) return (bytes / 1024).toFixed(1) + ' KB'
  if (bytes < 1024 * 1024 * 1024) return (bytes / 1024 / 1024).toFixed(1) + ' MB'
  return (bytes / 1024 / 1024 / 1024).toFixed(2) + ' GB'
}

/** 判断 MIME 类型是否为图片 */
export function isImage(mimeType: string): boolean {
  return mimeType.startsWith('image/')
}

/** 根据 MIME 类型获取对应的 Material Design 图标 */
export function getFileIcon(mimeType: string): string {
  if (!mimeType) return 'mdi-file'
  const type = mimeType.toLowerCase()
  if (type.startsWith('image/')) return 'mdi-file-image'
  if (type === 'application/pdf') return 'mdi-file-pdf-box'
  if (type.includes('word') || type.includes('msword')) return 'mdi-file-word'
  if (type.includes('excel') || type.includes('spreadsheet')) return 'mdi-file-excel'
  if (type.includes('powerpoint') || type.includes('presentation')) return 'mdi-file-powerpoint'
  if (type.includes('zip') || type.includes('rar') || type.includes('7z') || type.includes('gzip') || type.includes('tar')) return 'mdi-folder-zip'
  if (type.startsWith('text/')) return 'mdi-file-document'
  if (type.startsWith('audio/')) return 'mdi-file-music'
  if (type.startsWith('video/')) return 'mdi-file-video'
  return 'mdi-file'
}
