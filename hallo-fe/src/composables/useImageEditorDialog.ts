import ImageEditorDialog from '@/components/ImageEditorDialog.vue'
import type { EditResult } from '@/composables/useImageEditor'
import { mountAppComponent } from '@/utils/mountAppComponent'

export interface OpenImageEditorOptions {
  /** 待编辑图片：本地 blob 或远端地址 */
  imageUrl: string
  /** 保存产物的文件名（决定扩展名） */
  fileName?: string
  /** 编辑完成：结果去向由调用方决定（替换输入框节点 / 插入新图等） */
  onSave: (result: EditResult) => void
}

/** 当前实例的销毁函数：编辑器带模态遮罩，同时只应存在一个 */
let activeDestroy: (() => void) | null = null

/**
 * 命令式打开图片编辑器（挂到 #app，关闭后销毁）。
 * 与输入区无关：保存结果经 onSave 交给调用方处理。
 */
export function openImageEditor(options: OpenImageEditorOptions): void {
  if (activeDestroy) return

  const finish = () => {
    activeDestroy?.()
    activeDestroy = null
  }

  activeDestroy = mountAppComponent(ImageEditorDialog, {
    modelValue: true,
    imageUrl: options.imageUrl,
    fileName: options.fileName,
    onSave: (result: EditResult) => options.onSave(result),
    // 保存（500ms 关闭动画后）与取消最终都写回 false，此时销毁实例
    'onUpdate:modelValue': (visible: boolean) => {
      if (!visible) finish()
    },
  })
}
