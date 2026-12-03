import { useToast } from '@/composables/useToast'
import { MessageStatus } from '@/enums/messageEnum'
import { UserEnum } from '@/enums/userEnum'
import messageService from '@/services/messageService'
import { useLoginUserStore } from '@/stores/loginUserStore'
import { useSecondaryPanelStore, type PanelTab } from '@/stores/secondaryPanelStore'
import type { Message } from '@/types/message'
import { buildThreadTitleSuffix, truncateThreadTitleName } from '@/utils/threadUtil'
import type { SessionSource } from '@/views/chat/composables/session/sessionContext'
import { useThreadMessageSource } from '@/views/chat/composables/session/threadMessageSource'
import { storeToRefs } from 'pinia'
import type { Ref } from 'vue'
import { computed, ref, watch } from 'vue'

/**
 * 消息列会话（thread 模式）：根消息/回复加载、关注、已读游标推进、回复 WS、
 * 切 Tab 滚动恢复与聚焦请求消费。共享的列表/分页/输入区/灯箱由引擎提供。
 */
export function createThreadMode(deps: { tab: Ref<PanelTab | undefined> }): SessionSource {
  const secondaryPanelStore = useSecondaryPanelStore()
  const toast = useToast()

  const tab = deps.tab
  /** 搜索结果定位的回复 id；加载/滚动完成后清空，避免复用 Tab 时重复定位 */
  const targetMessageId = computed(() => tab.value?.targetMessageId ?? null)
  const isTabActive = computed(() => secondaryPanelStore.isTabActive(tab.value?.key ?? ''))
  /** 正在看本消息列：Tab 激活 ∧ 副面板有焦点（click 语义）。已读推进/红点亮灭均以此为准 */
  const watching = computed(() => isTabActive.value && secondaryPanelStore.panelFocused)

  const isGroup = computed(() => tab.value?.chatType === 'group')
  const chatType = computed<UserEnum>(() => (isGroup.value ? UserEnum.GROUP : UserEnum.USER))

  const followed = ref(false)
  /** 置顶根消息：thread 模式自持，不作为共享 ctx 的一部分 */
  const rootMessage = ref<Message | null>(null)

  const { source, loaderHooks, markThreadRead, setMountedActivated } = useThreadMessageSource(tab)

  return {
    chatType,
    source,
    loaderHooks,
    rootMessage,

    createBehavior(ctx, loader) {
      const loginUser = storeToRefs(useLoginUserStore()).user

      // ============ 本地状态 ============
      let rootLoadPromise: Promise<void> | null = null

      /** 列表内查找消息（消息列根消息翻到末页后也在其中） */
      const findLoaded = (match: (m: Message) => boolean) => loader.messages.value.find(match)

      const rootRecalled = computed(() => rootMessage.value?.status === MessageStatus.RECALLED)

      // 头部标题：会话名 14 字截断 + 消息列 id 兜底
      const title = computed(() => {
        const root = rootMessage.value
        if (root) {
          return truncateThreadTitleName(root.to.nickname, 14) || `消息列 ${root.id}`
        }
        return tab.value?.title ?? ''
      })

      // ============ 根消息加载 ============
      /** 懒取根消息（标题/发送目标/定位共用）：并发调用共用同一次请求 */
      const ensureRootMessage = () => {
        if (rootMessage.value) return Promise.resolve()
        if (!rootLoadPromise) {
          rootLoadPromise = (async () => {
            const t = tab.value
            if (!t) return
            try {
              const m = await messageService.getMessageById(t.threadId, t.chatType)
              if (!m) {
                throw new Error('消息列消息不存在')
              }
              // 末页可能已随回复返回根消息：优先复用列表里的同一对象，保证后续补丁作用于渲染节点
              rootMessage.value = findLoaded((x) => x.id === m.id) ?? m
              // 标题 = 会话名（超 5 字截断）+ 内容前缀；后缀单独存储，Tab 名称可收缩、后缀不被截断
              const base = truncateThreadTitleName(m.to.nickname) || `消息列 ${m.id}`
              const suffix = buildThreadTitleSuffix(m.content ?? [], m.status)
              secondaryPanelStore.setTabTitle(t.key, base, suffix)
            } catch (error) {
              toast.error((error as Error)?.message || '消息列加载失败')
              // 懒校验失败（消息已被清理/会话已删）→ 自动关闭该 Tab
              await secondaryPanelStore.closeTab(t.key)
            }
          })().finally(() => {
            rootLoadPromise = null
          })
        }
        return rootLoadPromise
      }

      // 翻到更早末页时根消息随回复进入列表（后端追加在页尾，reverse 后成为首项）：
      // 切换到列表里的同一对象，撤回/表情补丁才会同步到渲染节点
      watch(
        () => loader.messages.value[0],
        (first) => {
          if (first && first.id === tab.value?.threadId && first !== rootMessage.value) {
            rootMessage.value = first
          }
        }
      )

      /** 引用跳转：根消息/已加载回复直接滚动；否则按目标回复加载上下文 */
      const jumpToMessage = async (messageId: number) => {
        if (!tab.value) return
        if (!rootMessage.value) await ensureRootMessage()
        if (rootMessage.value?.id === messageId) {
          ctx.messageListRef.value?.scrollToMessage?.(messageId)
          return
        }
        await loader.load(messageId)
      }

      const handleThreadMessage = (message: Message) => {
        const t = tab.value
        if (!t || message.to.type !== t.chatType) return

        if (message.status === MessageStatus.RECALLED) {
          const root = rootMessage.value
          // 根消息可能还没随末页进入列表，这里单独补并同步 Tab 标题
          if (root && root.id === message.id) {
            root.status = MessageStatus.RECALLED
            if (root.from.uid !== loginUser.value?.uid) root.content = []
            secondaryPanelStore.setTabTitle(
              t.key,
              t.title,
              buildThreadTitleSuffix(root.content ?? [], root.status)
            )
          }
          loader.recall(message, loginUser.value?.uid)
          return
        }

        // 只处理本消息列的回复
        if (message.threadId !== t.threadId) return
        // 被回复、被@时关注按钮变化
        if (message.follow) {
          followed.value = true
        }
        loader.merge(message)
        // 自己发送的回显：乐观占位已在本地，仅回填 id/状态——不计未读、不推已读
        if (message.from.uid === loginUser.value?.uid) {
          return
        }
        if (watching.value) {
          markThreadRead(loader.messages.value)
        } else {
          // 未在看（未激活 / 激活但面板无焦点）：点亮红点提醒
          secondaryPanelStore.markUnread(t.key)
        }
      }

      // ============ 输入框聚焦消费 ============
      /** 面板从 width:0 展开时先经历 visibility/width 动画，焦点等两帧后 DOM 可见再落点 */
      const focusAfterPanelOpen = () => {
        requestAnimationFrame(() => {
          requestAnimationFrame(() => ctx.chatInputRef.value?.focus())
        })
      }
      const consumeFocusIfTargeted = () => {
        const pending = secondaryPanelStore.pendingFocusInput
        if (pending && tab.value && pending === tab.value.key && isTabActive.value) {
          secondaryPanelStore.consumeFocusInput()
          focusAfterPanelOpen()
        }
      }

      // ============ 本模式 watcher / 生命周期 ============
      // 消息列 Tab 可能在面板内 v-show 切换：切回后按原位置/贴底恢复（位置快照由列表在滚动时维护）
      watch(isTabActive, (active) => {
        if (active && secondaryPanelStore.isOpen) {
          ctx.messageListRef.value?.restoreScroll?.()
        }
      })

      // 进入「正在看」时推进已读（覆盖 切 Tab 激活、面板失焦后重新点击面板 两种时机）
      watch(watching, (now) => {
        if (now) {
          markThreadRead(loader.messages.value)
        }
      })
      // 聚焦请求指向本 Tab 且本 Tab 激活时消费
      watch(() => secondaryPanelStore.pendingFocusInput, consumeFocusIfTargeted)
      // 已打开的 Tab 收到新的搜索定位请求：重新按目标回复加载窗口（已在列表则直接定位）
      watch(targetMessageId, (id, previous) => {
        if (id && id !== previous) {
          void loader.load(id)
        }
      })

      return {
        onSent: () => {
          followed.value = true
        },
        canAddFiles: () => !rootRecalled.value,
        onFileAddRejected: () => toast.error('根消息已撤回，无法回复'),

        onMessage: handleThreadMessage,

        jumpToMessage,

        onMounted: () => {
          // 记录本次挂载是否处于激活态：决定回复加载完成后是否推进已读游标（打开即读）
          setMountedActivated(isTabActive.value)
          void loader.load(targetMessageId.value ?? undefined)
          void ensureRootMessage()
          // 新挂载的 Tab：openThread({focus:true}) 的聚焦请求可能发生在挂载之前（watch 不触发），这里补一次消费
          consumeFocusIfTargeted()
        },

        extras: {
          title,
          rootRecalled,
          followed,
          setFollowed: (value) => {
            followed.value = value
          },
        },
      }
    },
  }
}
