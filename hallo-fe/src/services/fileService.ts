import type { HttpResponse } from '@/types'
import type { UploadResult } from '@/types/file'
import httpService from '@/utils/httpUtil'

class FileService {
  /**
   * 上传文件，支持进度回调
   */
  async upload(file: File, onProgress?: (percent: number) => void): Promise<UploadResult> {
    const formData = new FormData()
    formData.append('file', file)

    const response = await httpService.upload<HttpResponse<UploadResult>>(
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
}

export default new FileService()
