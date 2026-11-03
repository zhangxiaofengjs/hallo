import { defineStore } from 'pinia'
import { ref } from 'vue'

/**
 * 空间设置弹窗（前台）的开关；弹窗实例在 MainLayoutView 渲染。
 * 入口只在当前空间角色 >= 管理员 时出现（见 TopBarMenu）。
 */
export const useSpaceSettingDialogStore = defineStore('space-setting-dialog', () => {
  const visible = ref(false)

  function open() {
    visible.value = true
  }

  return { visible, open }
})
