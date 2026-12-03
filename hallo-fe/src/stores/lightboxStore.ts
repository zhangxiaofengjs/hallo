import type { LightboxImage } from '@/components/ImageLightbox.vue'
import type { ImageSegment, Message } from '@/types/message'
import { defineStore } from 'pinia'
import { ref, shallowRef, watch } from 'vue'

/** 打开灯箱的面板：编辑动作要落回该面板的输入区 */
interface LightboxOpener {
  onEdit: (url: string, fileName: string) => void
}

/**
 * 图片灯箱（全局唯一实例，由 MainLayoutView 渲染）。
 * 图片集合与索引是打开瞬间的快照；「编辑」回调归属打开方面板，因为输入区是那个面板的兄弟组件。
 */
export const useLightboxStore = defineStore('lightbox', () => {
  const dialogVisible = ref(false)
  // 条目持有 Message：shallowRef 避免整棵消息树被深度代理
  const images = shallowRef<LightboxImage[]>([])
  const index = ref(0)
  const opener = shallowRef<LightboxOpener | null>(null)

  // 关闭后释放快照与回调（组件经 v-model 关闭时也会走到这里，不依赖调用方收尾）
  watch(dialogVisible, (visible) => {
    if (visible) return
    images.value = []
    index.value = 0
    opener.value = null
  })

  const open = (options: {
    images: LightboxImage[]
    index: number
    onEdit: (url: string, fileName: string) => void
  }) => {
    images.value = options.images
    index.value = options.index
    opener.value = { onEdit: options.onEdit }
    dialogVisible.value = true
  }

  const close = () => {
    dialogVisible.value = false
  }

  /** 灯箱内「编辑」：交给打开方面板把图片拉回输入区 */
  const edit = (_message: Message, segment: ImageSegment) => {
    const handler = opener.value?.onEdit
    if (!segment?.url || !handler) return
    close()
    handler(segment.url, segment.fileName ?? 'unknown')
  }

  return { dialogVisible, images, index, open, close, edit }
})
