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

/**
 * 系统文件访问 URL 前缀：`/file/{userUid}/{uuid}.{ext}`（相对路径，无 scheme、无 context-path，
 * 见后端 LocalFileStorageService / FileConfig urlPrefix）。用户普通超链接带 scheme 或以其他路径开头，
 * 用它把「文件链接」与普通链接可靠区分（气泡渲染/编辑器 md→doc 还原/摘要折叠共用）。
 */
export const SYSTEM_FILE_URL_PREFIX = '/file/'

/** url 是否为系统文件链接 */
export const isSystemFileUrl = (url: string): boolean =>
  url.startsWith(SYSTEM_FILE_URL_PREFIX)

/** 按扩展名粗分的文件图标映射（markdown 文件链接只有文件名/url，无 mime，按扩展名近似归类） */
const EXT_FILE_ICONS: Record<string, string> = {
  pdf: 'mdi-file-pdf-box',
  doc: 'mdi-file-word',
  docx: 'mdi-file-word',
  xls: 'mdi-file-excel',
  xlsx: 'mdi-file-excel',
  ppt: 'mdi-file-powerpoint',
  pptx: 'mdi-file-powerpoint',
  zip: 'mdi-folder-zip',
  rar: 'mdi-folder-zip',
  '7z': 'mdi-folder-zip',
  gz: 'mdi-folder-zip',
  tar: 'mdi-folder-zip',
  txt: 'mdi-file-document',
  md: 'mdi-file-document',
  csv: 'mdi-file-document',
  json: 'mdi-file-document',
  xml: 'mdi-file-document',
  png: 'mdi-file-image',
  jpg: 'mdi-file-image',
  jpeg: 'mdi-file-image',
  gif: 'mdi-file-image',
  webp: 'mdi-file-image',
  svg: 'mdi-file-image',
  mp3: 'mdi-file-music',
  wav: 'mdi-file-music',
  flac: 'mdi-file-music',
  mp4: 'mdi-file-video',
  avi: 'mdi-file-video',
  mkv: 'mdi-file-video',
  mov: 'mdi-file-video',
}

/** 从系统文件 url（`/file/…/uuid.ext`）末段扩展名取文件图标；取不到扩展名回退通用文件图标 */
export function fileIconFromUrl(url: string): string {
  const last = url.split(/[?#]/)[0].split('/').pop() || ''
  const ext = last.includes('.') ? last.split('.').pop()!.toLowerCase() : ''
  return (ext && EXT_FILE_ICONS[ext]) || 'mdi-file'
}
