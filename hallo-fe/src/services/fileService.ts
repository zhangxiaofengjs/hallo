import httpService from '@/utils/httpService'
import type { FileAttachment } from '@/types/message'
import type { HttpResponse } from '@/types'

class FileService {
  /**
   * 上传文件，支持进度回调
   */
  async upload(
    file: File,
    onProgress?: (percent: number) => void
  ): Promise<FileAttachment> {
    const formData = new FormData()
    formData.append('file', file)

    const response = await httpService.upload<HttpResponse<FileAttachment>>(
      '/file/upload',
      formData,
      {
        onUploadProgress: (progressEvent) => {
          if (progressEvent.total && onProgress) {
            const percent = Math.round((progressEvent.loaded * 100) / progressEvent.total)
            onProgress(percent)
          }
        },
      }
    )

    if (!response.success) {
      throw new Error(response.message || '文件上传失败')
    }

    return response.data
  }

  /** 获取文件访问完整 URL */
  getFileUrl(attachment: FileAttachment): string {
    return attachment.url
  }

}

export default new FileService()
