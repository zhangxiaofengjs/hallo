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

  /**
   * 上传自定义头像（头像专用端点：存 avatars/ 目录，带 5MB 与图片格式校验），
   * 返回可直接作为 avatar 值使用的 URL。
   */
  async uploadAvatar(file: File, oldAvatarUrl?: string): Promise<string> {
    const formData = new FormData()
    formData.append('file', file)
    if (oldAvatarUrl) {
      formData.append('oldAvatarUrl', oldAvatarUrl)
    }

    const response = await httpService.post<HttpResponse<{ url: string }>>(
      '/file/upload-avatar',
      formData
    )

    if (!response.success) {
      throw new Error(response.message || '头像上传失败')
    }

    return response.data.url
  }
}

export default new FileService()
