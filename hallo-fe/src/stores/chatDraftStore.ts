import { defineStore } from 'pinia'

/** TipTap 文档节点：只声明草稿判空用到的字段 */
interface DraftNode {
  type?: string
  text?: string
  content?: DraftNode[]
}

/**
 * 会话草稿 store：按会话 uid 保存输入框未发送的草稿（TipTap JSON 字符串），
 * 聊天面板写入、联系人/会话列表读取以展示草稿图标。
 * 模块级 store 跨组件存活，切换会话后草稿不丢失。
 */
export const useChatDraftStore = defineStore('chatDraft', {
  state: () => ({
    drafts: {} as Record<string, string>,
  }),
  getters: {
    /**
     * 判断某会话是否有「真实」草稿内容。
     * 空编辑器也会产出 {type:'doc',content:[{type:'paragraph'}]}，需递归检查
     * 文本 / @成员 / 图片 / 文件节点，纯空段落视为无草稿。
     */
    hasDraft:
      (state) =>
      (uid: string): boolean => {
        const json = state.drafts[uid]
        if (!json) return false
        try {
          const doc = JSON.parse(json) as { content?: DraftNode[] }
          const walk = (nodes: DraftNode[] | undefined): boolean => {
            if (!nodes) return false
            for (const n of nodes) {
              if (n.type === 'text' && (n.text || '').trim()) return true
              if (n.type && ['mention', 'inlineImage', 'inlineFile'].includes(n.type)) return true
              if (n.content && walk(n.content)) return true
            }
            return false
          }
          return walk(doc?.content)
        } catch {
          // 非 JSON（旧格式纯文本草稿）
          return json.trim().length > 0
        }
      },
  },
  actions: {
    setDraft(uid: string, json: string) {
      this.drafts[uid] = json
    },
    clearDraft(uid: string) {
      delete this.drafts[uid]
    },
  },
})
