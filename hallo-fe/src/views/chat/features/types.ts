import type { WsEvent } from '@/services/webSocketClient'
import type { MessageSegmentType } from '@/enums/messageEnum'
import type { SessionContext } from '@/views/chat/composables/session/sessionContext'
import type { Component } from 'vue'

/** 头部动作：组件自持外观与行为，自行读取会话上下文 */
export interface HeaderAction {
  id: string
  placement: 'header'
  order?: number
  component: Component
}

/** ⋮ 菜单动作：声明图标/文案，点击执行 run */
export interface MenuAction {
  id: string
  placement: 'menu'
  order?: number
  icon: string
  title: string
  run: (ctx: SessionContext) => void | Promise<void>
}

/** 输入区动作：渲染组件自身，动作与弹窗由组件自持 */
export interface InputAction {
  id: string
  placement: 'input'
  order?: number
  disabledWhen?: (ctx: SessionContext) => boolean
  component: Component
}

/** 会话区横幅：常驻渲染，不响应点击 */
export interface BannerAction {
  id: string
  placement: 'banner'
  order?: number
  /** 是否挂载该横幅（如依赖特性自身状态）；不满足时面板不渲染它 */
  visibleWhen?: (ctx: SessionContext) => boolean
  component: Component
}

export type FeatureAction = HeaderAction | MenuAction | InputAction | BannerAction

/** 面板解析后的头部动作：组件自行读取会话上下文 */
export interface HeaderActionItem {
  id: string
  placement: 'header'
  component: Component
}

/** 面板解析后的菜单动作：run 已绑定上下文，Header 不感知 ctx */
export interface MenuActionItem {
  id: string
  placement: 'menu'
  icon: string
  title: string
  run: () => void
}

/** 特性提供的消息段视图：某种特殊消息由哪个组件渲染 */
export interface MessageSegmentView {
  type: MessageSegmentType
  component: Component
}

/** 会话区特性：自描述横幅、动作与事件处理 */
export interface SessionFeature {
  id: string
  order?: number
  /** 不满足时：横幅、动作、事件全部不生效 */
  when?: (ctx: SessionContext) => boolean
  actions?: (ctx: SessionContext) => FeatureAction[]
  /** 本特性负责渲染的消息段（不受 when 影响：消息段是消息自身内容） */
  segmentViews?: MessageSegmentView[]
  /** 领域 WS 事件；ctx 只广播，归属过滤由特性自己负责 */
  onEvent?: (event: WsEvent, ctx: SessionContext) => void
  /** 会话切换或面板卸载：清理挂载在组件树外的资源（命令式弹窗等） */
  onDispose?: (reason: 'switch' | 'unmount') => void
}
