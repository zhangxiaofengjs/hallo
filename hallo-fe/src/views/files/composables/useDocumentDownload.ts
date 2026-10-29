import { useToast } from '@/composables/useToast'
import documentService from '@/services/documentService'
import type { DocumentNode } from '@/types/document'
import { downloadFile } from '@/utils/downloadUtil'

/** 下载文件库节点：落盘名用节点名，失败统一提示 */
export function useDocumentDownload() {
  const toast = useToast()

  const download = async (node: DocumentNode) => {
    if (!node.fileUid) {
      toast.error('文件不存在')
      return
    }
    try {
      await downloadFile(documentService.downloadUrl(node.fileUid), {
        fileName: node.name,
        onError: (error) => toast.error(error.message),
      })
    } catch (error) {
      toast.errorFn('下载失败')(error)
    }
  }

  return { download }
}
