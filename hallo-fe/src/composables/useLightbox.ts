import type { LightboxImage } from '@/components/ImageLightbox.vue'
import { MessageSegmentType } from '@/enums/messageEnum'
import { useLightboxStore } from '@/stores/lightboxStore'
import type { ImageSegment, Message } from '@/types/message'

interface UseLightboxOptions {
  /** 面板侧的消息来源 */
  getMessages: () => (Message | null)[]
  /** 灯箱「编辑」后：打开本面板输入区编辑器（url 已校验非空） */
  onEdit: (url: string, fileName: string) => void
}

/**
 * 图片灯箱的面板侧入口：图片集合与定位在这里算，弹窗状态与「编辑」回调交给 lightboxStore
 * （实例由 MainLayoutView 渲染，全局唯一）。
 */
export function useLightbox(options: UseLightboxOptions) {
  const { getMessages, onEdit } = options
  const store = useLightboxStore()

  const collectAllImageEntries = (): LightboxImage[] => {
    const entries: LightboxImage[] = []
    for (const m of getMessages()) {
      if (!m) continue
      for (const seg of m.content ?? []) {
        if (seg.type === MessageSegmentType.IMAGE) {
          if ((seg as ImageSegment).url) {
            entries.push({ message: m, segment: seg as ImageSegment })
          }
        }
      }
    }
    return entries
  }

  /**
   * 打开灯箱（由 MessageSegments 触发）。
   * imageKey 定位到具体图片：markdown 内嵌图传渲染后 <img> 的 src 属性值。
   */
  const openLightbox = (message: Message, imageKey: string) => {
    const allEntries = collectAllImageEntries()
    if (allEntries.length === 0) return
    let idx = -1
    if (imageKey) {
      idx = allEntries.findIndex(
        (e) =>
          e.message === message && (e.segment.fileUid === imageKey || e.segment.url === imageKey)
      )
      if (idx < 0) {
        idx = allEntries.findIndex(
          (e) => e.segment.fileUid === imageKey || e.segment.url === imageKey
        )
      }
    }
    if (idx < 0) {
      idx = allEntries.findIndex(
        (e) =>
          (message.uid && e.message.uid === message.uid) ||
          (message.id > 0 && e.message.id === message.id)
      )
    }
    store.open({
      images: allEntries,
      index: idx >= 0 ? idx : 0,
      onEdit,
    })
  }

  return { openLightbox }
}
