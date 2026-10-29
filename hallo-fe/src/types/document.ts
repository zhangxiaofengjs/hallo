/** 文档节点类型：0-文件夹, 1-文件 */
export enum DocumentNodeTypeEnum {
  FOLDER = 0,
  FILE = 1,
}

/** 文件库节点（文件夹与文件同构） */
export interface DocumentNode {
  /** 节点标识：进入目录、改名、删除、下载都用它 */
  uid: string
  /** 父节点 uid，根目录为 null */
  parentUid: string | null
  type: DocumentNodeTypeEnum
  name: string
  /** 物理文件 uid（仅文件节点） */
  fileUid?: string | null
  /** 文件大小（字节，仅文件节点） */
  fileSize?: number | null
  /** MIME 类型（仅文件节点） */
  mimeType?: string | null
  createdUserId?: number | null
  createdTime?: string | null
  updatedTime?: string | null
  /** 回收站批次号：非空即在回收站 */
  deletedBatch?: string | null
  deletedTime?: string | null
}
