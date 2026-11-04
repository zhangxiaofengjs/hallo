/**
 * 文件通用工具 —— 纯函数，零项目依赖
 */

/** 文件大小格式化：统一保留 1 位小数 */
export function formatFileSize(bytes: number): string {
  if (bytes < KB) return bytes + ' B'
  if (bytes < MB) return (bytes / KB).toFixed(1) + ' KB'
  if (bytes < GB) return (bytes / MB).toFixed(1) + ' MB'
  if (bytes < TB) return (bytes / GB).toFixed(1) + ' GB'
  return (bytes / TB).toFixed(1) + ' TB'
}

const KB = 1024
const MB = 1024 * KB
const GB = 1024 * MB
const TB = 1024 * GB

/** 单位后缀统一收敛到这里：B/KB/MB/GB/TB，与 formatFileSize 同口径 */
const UNIT_BYTES: Record<string, number> = { B: 1, KB, MB, GB, TB }

/**
 * 文件大小文本解析：30G / 500M / 2T / 512KB / 100B（大小写不限，允许空格与小数，
 * K/M/G/T 可省略后面的 B）。
 * 空串返回 null（调用方按“用默认”处理）；格式非法或非正数也返回 null。
 */
export function parseFileSize(text: string): number | null {
  const raw = text?.trim() ?? ''
  if (!raw) return null
  const match = raw.match(/^(\d+(?:\.\d+)?)\s*(B|KB|K|MB|M|GB|G|TB|T)$/i)
  if (!match) return null
  const num = Number(match[1])
  let unit = match[2].toUpperCase()
  if (unit.length === 1 && unit !== 'B') unit += 'B'
  if (!(num > 0)) return null
  return Math.round(num * UNIT_BYTES[unit])
}



/** 判断 MIME 类型是否为图片 */
export function isImage(mimeType: string): boolean {
  return mimeType.startsWith('image/')
}

/**
 * 系统文件访问 URL 前缀：`/file/{uid}`（相对路径，无 scheme、无 context-path，
 * 见后端 FileProcessor / FileConfig urlPrefix）。用户普通超链接带 scheme 或以其他路径开头，
 * 用它把「文件链接」与普通链接可靠区分（气泡渲染/编辑器 md→doc 还原/摘要折叠共用）。
 */
const SYSTEM_FILE_URL_PREFIX = '/file/'

/** url 是否为系统文件链接 */
export const isFileUrl = (url: string): boolean => url.startsWith(SYSTEM_FILE_URL_PREFIX)

/** 从系统文件链接中提取文件 UID */
export function fileUidFromUrl(url: string): string {
  const path = url.split(/[?#]/)[0]
  if (!path.startsWith(SYSTEM_FILE_URL_PREFIX)) return ''
  try {
    return decodeURIComponent(path.slice(SYSTEM_FILE_URL_PREFIX.length))
  } catch {
    return path.slice(SYSTEM_FILE_URL_PREFIX.length)
  }
}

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

/** 按扩展名取文件图标；首选文件名（url 现为 /file/{uid} 无扩展名，仅作兜底）；取不到扩展名回退通用文件图标 */
export function fileIconFromName(nameOrUrl: string): string {
  const last = nameOrUrl.split(/[?#]/)[0].split('/').pop() || ''
  const ext = last.includes('.') ? last.split('.').pop()!.toLowerCase() : ''
  return (ext && EXT_FILE_ICONS[ext]) || 'mdi-file'
}
