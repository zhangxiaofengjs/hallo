import { RECALL_WINDOW_MS } from '@/constants/messageConstant'
import { MessageSegmentType, MessageStatus } from '@/enums/messageEnum'
import type { CodeSegment, FileSegment, ImageSegment, LinkSegment, MentionSegment } from '@/types/message'
import { type Message } from '@/types/message'
import type { User } from '@/types/user'
import errorService from '@/utils/logUtil'
import { buildInlineImageNodeData } from '@/editor/extensions/inlineImageExtension'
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
  /** 添加待发送文件 */
  addPendingFiles: (files: File[]) => void
  /** 发送撤回请求（websocketStore.sendRecallRequest） */
  sendRecallRequest: (payload: {
    messageId: number
    fromUid: string
    type: string
    peerUid: string
  }) => void
}

const MENTION_ALL_ID = 'all'

export function useMessageRecall(options: UseMessageRecallOptions) {
  const {
    loginUser,
    peerUser,
    editor,
    memberNameMap,
    addPendingFiles,
    sendRecallRequest,
  } = options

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

  /** 重新编辑已撤回的消息：文本与 @ 标记恢复到编辑器，文件重新加入待发送列表 */
  async function reEditMessage(message: Message) {
    const segments = message.content ?? []
    const ed = editor()
    if (!ed) return

    // 构建 TipTap JSON content（paragraph > text + mention nodes；代码块为独立块级节点）
    const docContent: any[] = []
    let paragraphContent: any[] = []

    /** 把累积的段内内容刷成一个 paragraph 节点（连续文本/@ 保持在同一段落） */
    const flushParagraph = () => {
      if (paragraphContent.length > 0) {
        docContent.push({ type: 'paragraph', content: paragraphContent })
        paragraphContent = []
      }
    }

    for (const seg of segments) {
      if (seg.type === MessageSegmentType.TEXT) {
        paragraphContent.push({ type: 'text', text: seg.content })
      } else if (seg.type === MessageSegmentType.LINK) {
        const link = seg as LinkSegment
        // 恢复为输入框内 link mark（带 href），撤回重编辑后链接仍可再编辑
        paragraphContent.push({
          type: 'text',
          text: link.content,
          marks: [{ type: 'link', attrs: { href: link.href } }],
        })
      } else if (seg.type === MessageSegmentType.MENTION) {
        const mention = seg as MentionSegment
        // 先用段内昵称（新消息已随消息持久化），历史消息无昵称时用群成员表把 uid 解析回昵称
        const nickname = mention.nickname || memberNameMap?.()?.[mention.userUid] || mention.userUid
        paragraphContent.push({ type: 'mention', attrs: { id: mention.userUid, label: nickname } })
      } else if (seg.type === MessageSegmentType.MENTION_ALL) {
        paragraphContent.push({ type: 'mention', attrs: { id: MENTION_ALL_ID } })
      } else if (seg.type === MessageSegmentType.CODE) {
        const code = seg as CodeSegment
        flushParagraph()
        const codeBlock: any = {
          type: 'codeBlock',
          content: [{ type: 'text', text: code.content }],
        }
        if (code.language) {
          codeBlock.attrs = { language: code.language }
        }
        docContent.push(codeBlock)
      } else if (seg.type === MessageSegmentType.IMAGE) {
        const image = seg as ImageSegment
        if (!image.url) {
          continue
        }
        try {
          const response = await fetch(image.url)
          if (!response.ok) throw new Error('图片下载失败')
          const blob = await response.blob()
          const file = new File([blob], image.fileName ?? 'unknown', {
            type: image.mimeType ?? '',
          })
          // 行内图片 → 恢复到编辑器中（保持图文混排的位置）
          paragraphContent.push(buildInlineImageNodeData(file))
        } catch (error) {
          errorService.error(error)
        }
      } else if (seg.type === MessageSegmentType.FILE) {
        const fileSeg = seg as FileSegment
        if (!fileSeg.url) {
          continue
        }
        try {
          const response = await fetch(fileSeg.url)
          if (!response.ok) throw new Error('文件下载失败')
          const blob = await response.blob()
          const file = new File([blob], fileSeg.fileName ?? 'unknown', {
            type: fileSeg.mimeType ?? '',
          })
          addPendingFiles([file])
        } catch (error) {
          errorService.error(error)
        }
      }
    }
    flushParagraph()

    if (docContent.length > 0) {
      ed.commands.clearContent()
      ed.commands.setContent({ type: 'doc', content: docContent })
    }
  }

  return {
    canRecall,
    canReEdit,
    recallMessage,
    reEditMessage,
  }
}
