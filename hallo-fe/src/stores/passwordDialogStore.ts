import { defineStore } from 'pinia'
import { ref } from 'vue'

/** 修改密码弹窗的开关；弹窗实例在 MainLayoutView 渲染。 */
export const usePasswordDialogStore = defineStore('password-dialog', () => {
  const visible = ref(false)

  function open() {
    visible.value = true
  }

  return { visible, open }
})
