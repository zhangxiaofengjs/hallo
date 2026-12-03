import type { UserEnum } from '@/enums/userEnum'
import type { Message, MessageSegment } from '@/types/message'
import type { ComputedRef, Ref } from 'vue'

/**
 * 会话面板形态：main = 主聊天面板，thread = 消息列面板。
 */
export type SessionMode = 'main' | 'thread'

export interface ThreadContext {
  threadId: number
  rootMessage: Ref<Message | null>
  followed: Ref<boolean>
  setFollowed: (value: boolean) => void
  /** 头部标题：会话名 14 字截断 + 消息列 id 兜底（root 未就绪时取 Tab 标题） */
  title: ComputedRef<string>
  /** 根消息已撤回：输入区换成提示、不可回复 */
  rootRecalled: ComputedRef<boolean>
}

/** ChatInputView 对外方法（壳经 ref 传入，会话 composable 只调这些） */
export interface ChatInputHandle {
  getSegments: () => MessageSegment[]
  getText: () => string
  clear: () => void
  focus: (position?: 'end') => void
  insertInlineImage: (file: File) => void
  insertInlineFile: (file: File) => void
  insertSegments: (segments: MessageSegment[], position?: 'top') => void
  setSegments: (segments: MessageSegment[]) => void
}

/** MessageList 暴露能力（滚动 / 位置保持 / 消息集合） */
export interface MessageListHandle {
  /** 当前列表消息（每次访问取最新值；灯箱图集来源） */
  messages: Message[]
  scrollToBottom: (animate?: boolean) => void
  scrollToMessage?: (messageId: number) => void
  scrollMessageIntoView?: (message: Message) => void
  restoreScroll?: () => void
}

/** 输入区组合体：ChatInputView 只读的状态 + 发送/附件动作（v-model 内容在壳侧另行绑定） */
export interface ChatInputComposer {
  /** 当前草稿标识：会话切换时用于重置输入区瞬时提示 */
  draftKey: string
  chatType: UserEnum
  uploading: boolean
  uploadProgress: number
  /** 发送；broadcast 为「同时发送到主会话」（仅消息列回复生效） */
  send: (broadcast: boolean) => Promise<void>
  /** 当前草稿转成 .txt 并发送；可传入超限粘贴后的完整文本 */
  sendTextFile: (text?: string, broadcast?: boolean) => Promise<boolean>
  /** 图片/文件统一走光标处行内插入（附件栏已移除，无待发列表） */
  addPendingFiles: (files: FileList | File[]) => void
}
