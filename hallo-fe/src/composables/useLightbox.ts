import type { LightboxImage } from '@/components/ImageLightbox.vue'
import { MessageSegmentType } from '@/enums/messageEnum'
import type { ImageSegment, Message } from '@/types/message'
import { ref } from 'vue'

interface UseLightboxOptions {
  /** 面板侧的消息来源：灯箱图片从这些消息的 IMAGE 段里收集（主面板=会话消息；消息列=root+回复） */
  getMessages: () => (Message | null)[]
  /** 灯箱「编辑」后：打开输入区编辑器（ImageLightbox 不感知输入区，由面板接入；url 已校验非空） */
  onEdit: (url: string, fileName: string) => void
}

export function useLightbox(options: UseLightboxOptions) {
  const { getMessages, onEdit } = options

  const showLightbox = ref(false)
  const lightboxImages = ref<LightboxImage[]>([])
  const lightboxIndex = ref(0)

  /** 收集所有消息中的所有图片（每条消息可有多张图，每张图一个条目） */
  const collectAllImageEntries = (): LightboxImage[] => {
    const entries: LightboxImage[] = []
    for (const m of getMessages()) {
      if (!m) continue
      const imageSegs = (m.content ?? []).filter(
        (s) => s.type === MessageSegmentType.IMAGE && s.url
      ) as ImageSegment[]
      for (const seg of imageSegs) {
        entries.push({ message: m, segment: seg })
      }
    }
    return entries
  }

  // 打开灯箱（由 MessageSegmentRenderer 触发，fileUid 定位到具体图片）
  const openLightboxBySegment = (message: Message, fileUid: string) => {
    const allEntries = collectAllImageEntries()
    if (allEntries.length === 0) return
    // 优先按 fileUid 定位到具体图片，其次按消息定位
    let idx = allEntries.findIndex((e) => e.segment.fileUid === fileUid)
    if (idx < 0) {
      idx = allEntries.findIndex(
        (e) =>
          (message.uid && e.message.uid === message.uid) ||
          (message.id > 0 && e.message.id === message.id)
      )
    }
    lightboxImages.value = allEntries
    lightboxIndex.value = idx >= 0 ? idx : 0
    showLightbox.value = true
  }

  // 打开图片编辑器（从图片灯箱）—— 委托给面板接入的 onEdit（ChatInputArea 是面板的兄弟组件）
  const openEditorFromLightbox = (_message: Message, seg: ImageSegment) => {
    if (!seg?.url) return
    showLightbox.value = false
    onEdit(seg.url, seg.fileName ?? 'unknown')
  }

  return {
    showLightbox,
    lightboxImages,
    lightboxIndex,
    openLightboxBySegment,
    openEditorFromLightbox,
  }
}
