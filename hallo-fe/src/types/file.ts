import type { FileSegment, ImageSegment } from './message'

// ── 文件相关类型 ─────────────────────

/** 文件上传 API 响应 */
export interface UploadResult {
  fileUid: string
  url: string
  fileName: string
  fileSize: number
  mimeType: string
}

/** 待发送文件 */
export interface PendingFile {
  file: File
  previewUrl: string
}

/** 单条消息的媒体（图片 + 文件）上限 */
export const MAX_FILES_PER_SEND = 5

/** 上传后包装的消息段结果 */
export interface FileUploadResult {
  segment: ImageSegment | FileSegment
}
