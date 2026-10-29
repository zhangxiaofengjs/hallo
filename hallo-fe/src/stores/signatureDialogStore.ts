import { defineStore } from 'pinia'
import { ref } from 'vue'

/** 心情 / 个性签名弹窗的开关；弹窗实例在 MainLayoutView 渲染。 */
export const useSignatureDialogStore = defineStore('signature-dialog', () => {
  const visible = ref(false)

  function open() {
    visible.value = true
  }

  return { visible, open }
})
