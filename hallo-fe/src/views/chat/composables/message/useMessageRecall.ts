import { RECALL_WINDOW_MS } from '@/constants/messageConstant'
import { MessageSegmentType, MessageStatus } from '@/enums/messageEnum'
import type { MarkdownSegment, MentionSegment } from '@/types/message'
import { type Message } from '@/types/message'
import type { User } from '@/types/user'
import { toMarkdownSegments } from '@/views/chat/domain/segmentToMarkdown'
import type { Editor } from '@tiptap/vue-3'

interface UseMessageRecallOptions {
  /** 当前登录用户 */
  loginUser: () => User | null | undefined
  /** 当前会话对方（联系人或群组） */
  peerUser: () => User | undefined
  /** TipTap 编辑器实例 getter */
  editor: () => Editor | null | undefined
  /** 群成员 uid → 昵称 映射（把服务端丢失昵称的 uid 解析回昵称，与气泡渲染一致） */
  memberNameMap?: () => Record<string, string>
  /** 发送撤回请求（websocketStore.sendRecallRequest） */
  sendRecallRequest: (payload: {
    messageId: number
    fromUid: string
    type: string
    peerUid: string
  }) => void
}

const MENTION_ALL_ID = 'all'
function cleanTokenValue(value: string): string {
  return (value ?? '').replace(/["'[\]\\\r\n]/g, ' ')
}

function toMentionToken(userUid: string, label: string): string {
  return `[@ id="${cleanTokenValue(userUid)}" label="${cleanTokenValue(label)}"]`
}

export function useMessageRecall(options: UseMessageRecallOptions) {
  const { loginUser, peerUser, editor, memberNameMap, sendRecallRequest } = options

  /** 判断是否自己的消息、已落库、在撤回时间窗口内 */
  function isOwnMessageWithinWindow(message: Message): boolean {
    const user = loginUser()
    if (!user || message.from.uid !== user.uid) return false
    if (message.id <= 0) return false
    const elapsed = Date.now() - new Date(message.timestamp).getTime()
    return elapsed < RECALL_WINDOW_MS
  }

  /** 右键菜单中是否显示"撤回"选项 */
  function canRecall(message: Message): boolean {
    if (!isOwnMessageWithinWindow(message)) return false
    return message.status !== MessageStatus.RECALLED
  }

  /** 撤回后的消息是否显示"重新编辑"链接 */
  function canReEdit(message: Message): boolean {
    if (!isOwnMessageWithinWindow(message)) return false
    return message.status === MessageStatus.RECALLED
  }

  /** 发送撤回请求 */
  function recallMessage(message: Message) {
    const user = loginUser()
    const peer = peerUser()
    if (!user || !peer) return
    // 防御性检查：只能撤回自己发送的、在时间窗口内的、未被撤回的消息
    if (!isOwnMessageWithinWindow(message)) return
    if (message.status === MessageStatus.RECALLED) return
    sendRecallRequest({
      messageId: message.id,
      fromUid: user.uid,
      type: peer.type,
      peerUid: peer.uid,
    })
  }

  /** 重新编辑已撤回的消息：把存储内容合成 markdown 串，经 md→doc 解析还原到编辑器
   * （保留原样式/代码块/行内图位置，与展示层同一 markdown 方言）。 */
  async function reEditMessage(message: Message) {
    const segments = message.content ?? []
    const ed = editor()
    if (!ed) return

    // 先把存储段归一为「文本 markdown、对象留节点」：历史旧格式（TEXT/LINK/CODE/含真实 url 的
    // IMAGE/FILE 节点段）会被折进 markdown（文件折成 `[文件名](/file/…)`，还原时由行内文件节点
    // 按 /file/ 链接识别成 chip），已规范化的消息原样通过。
    const normalized = toMarkdownSegments(segments)

    // 合成一个 markdown 串：MARKDOWN 段原文保留，@ 标记恢复成短代码 token（与展示层同款
    // `[@ id="…" label="…"]`，渲染端解析回节点），保持图文/@ 在文本流中的原始交错位置
    const mdParts: string[] = []
    for (const seg of normalized) {
      if (seg.type === MessageSegmentType.MENTION) {
        const mention = seg as MentionSegment
        // 先用段内昵称（新消息已随消息持久化），历史消息无昵称时用群成员表把 uid 解析回昵称
        const nickname = mention.nickname || memberNameMap?.()?.[mention.userUid] || mention.userUid
        mdParts.push(toMentionToken(mention.userUid, nickname))
      } else if (seg.type === MessageSegmentType.MENTION_ALL) {
        mdParts.push(toMentionToken(MENTION_ALL_ID, '所有人'))
      } else if (seg.type === MessageSegmentType.MARKDOWN) {
        mdParts.push((seg as MarkdownSegment).content)
      }
      // toMarkdownSegments 之后仍残留的 IMAGE/FILE 均为无 url 的异常数据（无法上传），直接丢弃
    }

    // 只裁掉文末空行（避免解析出多余空段落）；行尾空格/文字原样保留
    const md = mdParts.join('').replace(/\n+$/, '')
    if (md) {
      ed.commands.clearContent()
      ed.commands.setContent(md, { contentType: 'markdown' })
    }
  }

  return {
    canRecall,
    canReEdit,
    recallMessage,
    reEditMessage,
  }
}
