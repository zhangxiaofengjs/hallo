import { ref } from 'vue'

/** 全局搜索关键词（顶栏搜索框 → 通讯录列表共享） */
const keyword = ref('')

/**
 * 共享的搜索关键词。
 * 模块级 ref 保证顶栏搜索框与侧边栏列表读写同一状态，
 * 输入即时过滤，路由切换不丢失。
 */
export function useContactSearch() {
  return { keyword }
}
