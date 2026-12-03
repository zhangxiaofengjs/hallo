import type { Message } from '@/types/message'

/**
 * 右键菜单条目：动作与分隔线同处一个有序列表，由会话引擎按当前消息过滤后交给面板渲染。
 * 新增菜单项只需在 useMessageMenuItems 里加一条，不必改模板。
 */
export interface MessageActionMenuItem {
  id: string
  icon: string
  title: string
  /** 条目顺序（升序），未指定按 0 */
  order?: number
  /** 该消息上是否出现此项（发送中、已撤回、非根消息等） */
  when: (message: Message) => boolean
  /** 面板点击时传入当前消息 */
  run: (message: Message) => void | Promise<void>
}

/** 分隔线：没有 run，靠 order 决定夹在哪两项之间 */
export interface MessageDividerMenuItem {
  id: string
  /** 必填：否则会排到列表最前面 */
  order: number
}

export type MessageMenuItem = MessageActionMenuItem | MessageDividerMenuItem

/**
 * 分隔线与动作靠有没有 run 区分。分隔线的 order 必填，因此收窄时不会把动作项并进来
 * （反过来用 isMessageAction 会因分隔线结构上是动作的子集，把 false 分支塌成 never）。
 */
export function isDivider(item: MessageMenuItem): item is MessageDividerMenuItem {
  return !('run' in item)
}
