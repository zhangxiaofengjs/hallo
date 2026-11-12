import type { LightboxImage } from '@/components/ImageLightbox.vue'
import type { UserEnum } from '@/enums/userEnum'
import type { WsEvent } from '@/services/webSocketClient'
import type { PanelTab } from '@/stores/secondaryPanelStore'
import type { ImageSegment, Message, MessageSegment } from '@/types/message'
import type { User } from '@/types/user'
import type { DisplayItem } from '@/views/chat/composables/message/useMessageDisplay'
import type { Editor } from '@tiptap/vue-3'
import type { ComputedRef, Ref, WritableComputedRef } from 'vue'

/** ConversationPanel 的面板 props：mode 静态二选一（chat 带会话对象；thread 带消息列 Tab） */
export interface SessionPanelProps {
  mode: 'chat' | 'thread'
  /** chat：当前会话对象（初始/路由跳转期间可为空） */
  user?: User
  targetMessageId?: number | null
  /** chat：每次搜索结果定位请求的令牌；同一消息重复定位时用于重新触发滚动与闪烁 */
  targetMessageFocus?: string | null
  /** thread：消息列 Tab（实例与 Tab 一一对应，SecondaryPanelView 按 key 复用） */
  tab?: PanelTab
}

// ── DOM 最小结构契约 ──────────────────────────────────────
// 会话 composable 只需子组件暴露方法的子集。用结构契约而非在 .ts 里引 .vue 的
// InstanceType，避免 .ts 依赖 SFC 实例类型；壳里类型完备的 ref 天然可赋给这些子集。

/** ChatInputArea 对外方法（壳经 ref 传入，会话 composable 只调这些） */
export interface ChatInputAreaLike {
  getSegments: () => MessageSegment[]
  getText: () => string
  clearContent: () => void
  focusInput: () => void
  openEditor: (url: string, fileName: string) => void
  insertInlineImage: (file: File) => void
  insertInlineFile: (file: File) => void
  editor: Editor | null
}

/** MessageList 暴露方法（滚动 / 位置保持） */
export interface MessageListLike {
  scrollToBottom: (animate?: boolean) => void
  isNearBottom: () => boolean
  preserveScrollOnPrepend: () => (() => void) | undefined
  scrollToMessage?: (messageId: number) => void
  captureScroll?: () => void
  restoreScroll?: () => void
  startInitialBottomPin?: () => void
  cancelInitialBottomPin?: () => void
}

/** ChatHeader.groupFeature（群功能宿主）暴露面的最小结构契约 */
export interface GroupFeatureLike {
  groupUsers?: User[]
  memberNameMap?: Record<string, string>
  loadGroupSession?: () => Promise<void>
  view?: (announcementId: number) => unknown
}

export interface ChatHeaderLike {
  groupFeature?: GroupFeatureLike | undefined
}

/** CheckinCenter（群签到中心）最小结构契约：横幅/弹窗自持，会话侧只驱动事件与开弹窗 */
export interface CheckinCenterLike {
  handleEvent: (event: WsEvent) => void
  openDetail: (checkinId: number) => void
  openCreate: () => void
  openHistory: () => void
}

// ── 按子组件关注面划分的分组类型 ──────────────────────────
// 会话 ctx 把 30+ 个扁平成员按「消息流 / 分页 / 消息操作 / 输入区 / 弹窗」拆成几组
// 对象，壳只解构这几组再整体下发给子组件——模板绑定数随之收敛。组由 reactive() 打包
// ref/computed ⇒ 子组件读 props.xx.成员 即得解包后的值且保持响应性（无需每处 .value）。

/** MessageList「feed」组：消息流渲染所需的列表 + 展示上下文 */
export interface MessageFeed {
  items: DisplayItem[]
  /** 是否群聊（决定对方消息是否显示昵称行） */
  isGroup: boolean
  /** 群成员 uid → 昵称 映射（渲染 @ 时把历史消息的 uid 解析回昵称） */
  memberNameMap: Record<string, string>
  /** 可配置的表情反应集合（系统配置，管理后台可改；渲染反应选择器用） */
  reactions: string[]
}

/** MessageList「paging」组：分页/滚动状态 + 置顶根消息 + 向两个方向加载的动作 */
export interface MessagePaging {
  /** 置顶根消息（消息列面板）：hasMoreOlder 翻尽后展示在回复上方；chat 恒 null */
  rootMessage: Message | null
  isLoadingOlder: boolean
  hasMoreOlder: boolean
  /** 是否已尝试过加载更早消息（主面板「消息已到顶部」门控；消息列不要求翻页触发过） */
  hasTriedLoadOlder: boolean
  isLoadingNewer: boolean
  /** 是否启用「向更新方向」分页（chat 始终启用；thread 在搜索结果定位到历史位置后启用） */
  enableNewer: boolean
  /** 「到底了」是否无需 hasTriedLoadOlder 门控（消息列初次不满一页即显示） */
  doneImmediate: boolean
  /** 顶部「到底了」文案（chat「消息已到顶部」/ thread「消息列开始」） */
  topDoneText: string
  /** 隐藏回复数行（消息列面板的根/回复不渲染回复数行） */
  showThreadInfo: boolean
  loadOlderMessages: () => Promise<void>
  loadNewerMessages: () => Promise<void>
}

/** MessageList「messageActions」组：单条消息的可用性与操作（撤回/重编/回复/转发/灯箱/公告） */
export interface MessageActions {
  canRecall: (message: Message) => boolean
  recallMessage: (message: Message) => Promise<void>
  reEditMessage: (message: Message) => Promise<void>
  handleItemReply: (message: Message) => void
  /** 引用：把消息以引用块插到当前会话输入框最上方 */
  handleItemQuote: (message: Message) => void
  /** 转发：打开选择目标弹窗（chat 本地插入自己；thread 仅转发） */
  handleForward: (message: Message) => void
  /** 点击消息内图片 → 灯箱定位打开 */
  openLightboxBySegment: (message: Message, imageKey: string) => void
  /** 公告卡片点击（thread 无公告，走空操作） */
  handleAnnouncementClick: (announcementId: number) => void
  /** 签到卡片/催办「去签到」点击 → 打开签到详情（thread 无签到，走空操作） */
  handleCheckinDetail: (checkinId: number) => void
  /** 点击引用卡片 → 跳转到原消息（必要时加载上下文窗口） */
  jumpToMessage: (messageId: number) => void
  /** 切换表情反应（已点→取消，未点→添加） */
  toggleReaction: (message: Message, reaction: string) => Promise<void>
}

/** ChatInputArea 输入态：会话类型 + 可 @ 成员 + 上传态 + 占位（v-model 内容在壳侧另行绑定） */
export interface ChatComposer {
  /** 当前草稿标识：会话切换时用于重置输入区瞬时提示 */
  draftKey: string
  chatType: UserEnum
  disabled: boolean
  /** 可 @ 成员列表（群：成员；单聊/私聊消息列：空数组） */
  mentionUsers: User[]
  uploading: boolean
  uploadProgress: number
  /** 输入区占位文案（chat「请输入消息」/ thread「输入回复」） */
  placeholder: string
}

/** 输入区全组：在 ChatComposer 之上追加发送/加附件动作（壳绑定 @send/@file-add 等事件用） */
export interface SessionComposer extends ChatComposer {
  send: () => Promise<void>
  /** 当前草稿转成 .txt 并发送；可传入超限粘贴后的完整文本 */
  sendTextFile: (text?: string) => Promise<boolean>
  /** 图片/文件统一走光标处行内插入（附件栏已移除，无待发列表） */
  addPendingFiles: (files: FileList | File[]) => void
}

/** 弹窗组：灯箱 + 转发目标选择（两者是会话级的模态，壳持有它们的显隐与回调） */
export interface SessionModals {
  showLightbox: boolean
  lightboxImages: LightboxImage[]
  lightboxIndex: number
  /** 灯箱内「编辑」→ 拉回输入区（chat 打开编辑器上传；thread 不适用，来自 useLightbox 默认空操作） */
  openEditorFromLightbox: (message: Message, segment: ImageSegment) => void
  showForwardDialog: boolean
  handleForwardConfirm: (targets: User[]) => Promise<void>
}

// ── 会话 composable 返回类型 ───────────────────────────────
// 两个 composable 各自完整返回本 mode 的全部行为与状态；壳按当前 mode 取其中一份
// 解构成少数几组对象绑定到模板。组内成员以「解包后的值类型」声明（reactive() 打包 ⇒
// 实际运行即这些值的实时读），v-model 必需的 messageInput/broadcastReply 及壳级
// isLoadingMessage 仍留在顶层（以 Ref 类型声明，供壳解构后模板自动解包）。

export interface SessionCtxCommon {
  feed: MessageFeed
  paging: MessagePaging
  messageActions: MessageActions
  composer: SessionComposer
  modals: SessionModals
  /** v-card loading（仅 chat 切会话时置位；thread 恒 false） */
  isLoadingMessage: Ref<boolean>
  /** 输入草稿（v-model，壳持有） */
  messageInput: WritableComputedRef<string>
  /** 广播勾选（v-model，壳持有） */
  broadcastReply: WritableComputedRef<boolean>
}

export interface ChatSessionCtx extends SessionCtxCommon {
  /** 公告删除 → 置灰列表内对应卡片 */
  markAnnouncementMessagesDeleted: (announcementId: number) => void
  /** 公告编辑 → 置灰旧卡片（按消息 ID）并补滚 */
  handleAnnouncementUpdated: (oldMessageId: number) => void
}

export interface ThreadSessionCtx extends SessionCtxCommon {
  /** 会话名 14 字截断 + 消息列 id 兜底（root 未就绪时取 Tab 标题） */
  headerTitle: ComputedRef<string>
  followed: Ref<boolean>
  followLoading: Ref<boolean>
  handleFollowToggle: () => Promise<void>
  doUnfollow: () => Promise<void>
}
