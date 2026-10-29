import type { HttpResponse } from '@/types'
import type { DocumentNode } from '@/types/document'
import BizError from '@/utils/bizErrorUtil'
import httpService from '@/utils/httpUtil'
import { AxiosHeaders } from 'axios'

/** 文件库：根目录 / 目录内容 / 上传 / 回收站 / 权限 */
class DocumentService {
  /** 首页根目录（一个空间可以有多个根） */
  listRoots = async (): Promise<DocumentNode[]> => {
    const response = await httpService.get<HttpResponse<DocumentNode[]>>('/document/roots')
    return this.unwrap(response, '获取文件库失败')
  }

  /** 列目录内容（文件夹在前、文件在后） */
  listChildren = async (parentUid: string, keyword = ''): Promise<DocumentNode[]> => {
    const response = await httpService.get<HttpResponse<DocumentNode[]>>('/document/children', {
      params: { parentUid, keyword },
      headers: AxiosHeaders.from({}),
    })
    return this.unwrap(response, '获取目录内容失败')
  }

  /** 新建文件夹 */
  createFolder = async (parentUid: string | null, name: string): Promise<DocumentNode> => {
    const response = await httpService.post<HttpResponse<DocumentNode>>('/document/folder', {
      parentUid,
      name,
    })
    return this.unwrap(response, '新建文件夹失败')
  }

  /**
   * 上传文件到指定目录，支持进度回调。
   * 同名冲突由后端判定：自己传的文件覆盖，别人的报错。
   */
  upload = async (
    parentUid: string | null,
    file: File,
    onProgress?: (percent: number) => void
  ): Promise<DocumentNode> => {
    const formData = new FormData()
    formData.append('file', file)
    if (parentUid) {
      formData.append('parentUid', parentUid)
    }
    const response = await httpService.upload<HttpResponse<DocumentNode>>(
      '/document/upload',
      formData,
      {
        onUploadProgress: (progressEvent) => {
          if (progressEvent.total && onProgress) {
            onProgress(Math.round((progressEvent.loaded * 100) / progressEvent.total))
          }
        },
      }
    )
    return this.unwrap(response, '上传失败')
  }

  /** 重命名（文件夹/文件都可改） */
  rename = async (uid: string, name: string): Promise<void> => {
    const response = await httpService.put<HttpResponse<null>>(`/document/${uid}/name`, { name })
    this.unwrap(response, '重命名失败')
  }

  /** 删除：整棵子树进回收站，返回批次号 */
  remove = async (uid: string): Promise<string> => {
    const response = await httpService.delete<HttpResponse<string>>(`/document/${uid}`)
    return this.unwrap(response, '删除失败')
  }

  /** 回收站列表（后端按可见性过滤） */
  listTrash = async (): Promise<DocumentNode[]> => {
    const response = await httpService.get<HttpResponse<DocumentNode[]>>('/document/trash', {
      headers: AxiosHeaders.from({}),
    })
    return this.unwrap(response, '获取回收站失败')
  }

  /** 按批次还原 */
  restore = async (batch: string): Promise<void> => {
    const response = await httpService.post<HttpResponse<null>>(
      `/document/trash/${batch}/restore`
    )
    this.unwrap(response, '还原失败')
  }

  /** 按批次彻底删除 */
  purge = async (batch: string): Promise<void> => {
    const response = await httpService.delete<HttpResponse<null>>(`/document/trash/${batch}`)
    this.unwrap(response, '彻底删除失败')
  }

  /** 下载地址：物理文件 uid，权限按空间成员 +（被文件库节点引用时）节点可见性判定 */
  downloadUrl = (fileUid: string): string => `/file/${fileUid}`

  private unwrap<T>(response: HttpResponse<T>, fallback: string): T {
    if (!response?.success) {
      throw new BizError('', response?.message || fallback)
    }
    return response.data
  }
}

export default new DocumentService()
