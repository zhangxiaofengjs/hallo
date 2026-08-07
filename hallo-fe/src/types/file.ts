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
