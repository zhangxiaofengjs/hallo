<template>
  <!-- 单根节点包裹：父组件 v-show 作用于多根组件（Fragment）时不生效（el 为文本锚点），
       会导致所有 Tab 的消息列面板同时渲染堆叠；单根后 v-show 才能正确隐藏非激活 Tab -->
  <div class="h-100 thread-panel-root">
    <v-card
      flat
      class="d-flex flex-column h-100 thread-panel">
      <!-- 头部：会话名 + 关注按钮（min-w-0 允许收缩，标题文本自动省略，按钮保持完整） -->
      <v-card-title class="pa-2 d-flex align-center flex-wrap flex-grow-0 min-w-0">
        <div class="flex-grow-1 min-w-0">
          <div class="text-h6 text-left text-truncate">{{ headerTitle }}</div>
        </div>
        <v-btn
          v-if="!followed"
          variant="tonal"
          size="small"
          prepend-icon="mdi-bell-plus-outline"
          class="flex-shrink-0 ml-auto"
          :loading="followLoading"
          @click="handleFollowToggle"
        >
          关注
        </v-btn>
        <!-- 已关注 → 点击弹出取关确认（ConfirmPopover 气泡；确认后 doUnfollow） -->
        <ConfirmPopover
          v-else
          placement="left"
          title="取消关注"
          message="确定不再关注此消息列吗？将不再收到桌面通知。"
          class="flex-shrink-0 ml-auto"
          @confirm="doUnfollow"
        >
          <template #activator>
            <v-btn
              variant="tonal"
              size="small"
              color="primary"
              prepend-icon="mdi-bell-check"
              class="flex-shrink-0"
              :loading="followLoading"
            >
              已关注
            </v-btn>
          </template>
        </ConfirmPopover>
      </v-card-title>
      <v-divider></v-divider>
      <!-- 消息区：根消息 + 回复列表 -->
      <v-card-text
        ref="messageListContainerRef"
        class="pa-0 overflow-y-auto flex-1-1-0 h-scrollbar"
        @scroll="handleScroll"
      >
        <!-- 顶部状态提示：始终占位，避免出现/消失时页面抖动。「消息列开始」在 hasMoreOlder 翻尽时显示——
             不满一页的消息列初次加载后即显示，满一页则向上翻到底后显示（与主面板「消息已到顶部」不同：不要求翻页触发过） -->
        <div
          class="d-flex justify-center align-center"
          style="min-height: 36px">
          <span
            v-show="isLoadingOlder"
            class="loading-indicator-text">消息加载中...</span>
          <span
            v-show="!hasMoreOlder && !isLoadingOlder"
            class="loading-indicator-text"
          >
            消息列开始
          </span>
        </div>
        <v-list class="pa-0">
          <!-- 根消息：惰性加载（初次只加载最新回复，翻到最顶部后再补加载），失败由 toast + 自动关闭 Tab（懒校验）处理，无需加载中/失败占位 -->
          <v-list-item class="pl-2 pr-2 pt-2 pb-1">
            <template v-if="showRoot && root">
              <div
                v-if="root.status === MessageStatus.RECALLED"
                class="d-flex justify-center"
              >
                <v-card
                  flat
                  class="recalled-card"
                  style="max-width: fit-content"
                  @contextmenu.prevent="openMessageContextMenu($event, root)"
                >
                  <v-card-text class="py-1 px-3 text-caption text-grey text-center">
                    <template v-if="root.from.uid === loginUser?.uid">你撤回了一条消息</template>
                    <template v-else-if="root.to.type === UserEnum.GROUP">
                      {{ root.from.nickname }} 撤回了一条消息
                    </template>
                    <template v-else>对方撤回了一条消息</template>
                  </v-card-text>
                </v-card>
              </div>
              <div
                v-else-if="root.from.uid === loginUser?.uid"
                class="d-flex align-start justify-end message-row"
              >
                <div class="d-flex flex-column align-end flex-grow-1 message-col">
                  <v-card
                    flat
                    class="message-card message-sent"
                    @contextmenu.prevent="openMessageContextMenu($event, root)"
                  >
                    <v-card-text class="pt-2 pl-3 pr-3 pb-2">
                      <MessageSegmentRenderer
                        :segments="root.content ?? []"
                        :member-name-map="memberNameMap"
                        @lightbox="openRootLightbox"
                        @image-loaded="handleImageLoaded"
                      />
                    </v-card-text>
                  </v-card>
                </div>
                <div class="pl-2">
                  <v-avatar
                    :color="toolService.getAvatarColor(root.from.uid)"
                    :text="root.from.nickname?.substring(0, 1) || ''"
                    :image="resolveAvatarUrl(loginUser?.avatar)"
                    size="33"
                    class="text-h6"
                  ></v-avatar>
                </div>
              </div>
              <div
                v-else
                class="d-flex align-start message-row">
                <div class="pr-2">
                  <v-avatar
                    :color="toolService.getAvatarColor(root.from.uid)"
                    :text="root.from.nickname?.substring(0, 1) || ''"
                    :image="resolveAvatarUrl(root.from.avatar)"
                    size="33"
                    class="text-h6"
                  ></v-avatar>
                </div>
                <div class="d-flex flex-column align-start flex-grow-1 message-col">
                  <div
                    v-if="isGroupThread"
                    class="text-caption text-grey mb-1 mt-n1">
                    {{ root.from.nickname }}
                  </div>
                  <v-card
                    flat
                    class="message-card message-received"
                    @contextmenu.prevent="openMessageContextMenu($event, root)"
                  >
                    <v-card-text class="pt-2 pl-3 pr-3 pb-2">
                      <MessageSegmentRenderer
                        :segments="root.content ?? []"
                        :member-name-map="memberNameMap"
                        @lightbox="openRootLightbox"
                        @image-loaded="handleImageLoaded"
                      />
                    </v-card-text>
                  </v-card>
                </div>
              </div>
              <v-divider class="my-2"></v-divider>
            </template>
          </v-list-item>
          <!-- 回复列表 -->
          <template
            v-for="item in displayItems"
            :key="item.key">
            <div
              v-if="item.type === 'time-separator'"
              class="d-flex align-center justify-center py-2"
            >
              <span class="date-separator-text">{{ item.time }}</span>
            </div>
            <v-list-item
              v-else
              class="pl-2 pr-2 pt-1 pb-1">
              <div
                v-if="item.message.status === MessageStatus.RECALLED"
                class="d-flex justify-center"
              >
                <v-card
                  flat
                  class="recalled-card"
                  style="max-width: fit-content"
                  @contextmenu.prevent="openMessageContextMenu($event, item.message)"
                >
                  <v-card-text class="py-1 px-3 text-caption text-grey text-center">
                    <template v-if="item.message.from.uid === loginUser?.uid">
                      你撤回了一条消息
                    </template>
                    <template v-else-if="item.message.to.type === UserEnum.GROUP">
                      {{ item.message.from.nickname }} 撤回了一条消息
                    </template>
                    <template v-else>对方撤回了一条消息</template>
                  </v-card-text>
                </v-card>
              </div>
              <div
                v-else-if="item.message.from.uid === loginUser?.uid"
                class="d-flex align-start justify-end message-row"
              >
                <div class="d-flex flex-column align-end flex-grow-1 message-col">
                  <v-card
                    flat
                    class="message-card message-sent"
                    @contextmenu.prevent="openMessageContextMenu($event, item.message)"
                  >
                    <v-card-text class="pt-2 pl-3 pr-3 pb-2">
                      <MessageSegmentRenderer
                        :segments="item.message.content ?? []"
                        :member-name-map="memberNameMap"
                        @lightbox="(fileUid: string) => openLightboxBySegment(item.message, fileUid)"
                        @image-loaded="handleImageLoaded"
                      >
                        <template
                          v-if="item.message.sendStatus !== undefined"
                          #trailing>
                          <v-icon
                            :icon="
                              item.message.sendStatus === SendStatus.SENDING
                                ? 'mdi-sync'
                                : item.message.sendStatus === SendStatus.SEND_SUCCESS
                                  ? 'mdi-check-circle'
                                  : 'mdi-close-circle'
                            "
                            :class="{ rotating: item.message.sendStatus === SendStatus.SENDING }"
                            color="grey-lighten-1"
                            size="x-small"
                          />
                        </template>
                      </MessageSegmentRenderer>
                    </v-card-text>
                  </v-card>
                </div>
                <div class="pl-2">
                  <v-avatar
                    :color="toolService.getAvatarColor(item.message.from.uid)"
                    :text="item.message.from.nickname?.substring(0, 1) || ''"
                    :image="resolveAvatarUrl(loginUser?.avatar)"
                    size="33"
                    class="text-h6"
                  ></v-avatar>
                </div>
              </div>
              <div
                v-else
                class="d-flex align-start message-row">
                <div class="pr-2">
                  <v-avatar
                    :color="toolService.getAvatarColor(item.message.from.uid)"
                    :text="item.message.from.nickname?.substring(0, 1) || ''"
                    :image="resolveAvatarUrl(item.message.from.avatar)"
                    size="33"
                    class="text-h6"
                  ></v-avatar>
                </div>
                <div class="d-flex flex-column align-start flex-grow-1 message-col">
                  <div
                    v-if="isGroupThread"
                    class="text-caption text-grey mb-1 mt-n1">
                    {{ item.message.from.nickname }}
                  </div>
                  <v-card
                    flat
                    class="message-card message-received"
                    @contextmenu.prevent="openMessageContextMenu($event, item.message)"
                  >
                    <v-card-text class="pt-2 pl-3 pr-3 pb-2">
                      <MessageSegmentRenderer
                        :segments="item.message.content ?? []"
                        :member-name-map="memberNameMap"
                        @lightbox="(fileUid: string) => openLightboxBySegment(item.message, fileUid)"
                        @image-loaded="handleImageLoaded"
                      />
                    </v-card-text>
                  </v-card>
                </div>
              </div>
            </v-list-item>
          </template>
        </v-list>
      </v-card-text>
      <!-- 输入区（与主面板相同） -->
      <ChatInputArea
        ref="chatInputAreaRef"
        v-model="messageInput"
        v-model:broadcast="broadcastReply"
        :pending-files="pendingFiles"
        :uploading="uploading"
        :upload-progress="uploadProgress"
        :mention-users="isGroupThread ? groupUsers : []"
        :enable-mention-all="isGroupThread"
        placeholder="输入回复"
        @send="sendReply"
        @file-add="addPendingFiles"
        @file-remove="removePendingFile"
      />
    </v-card>
    <!-- 图片灯箱 -->
    <image-lightbox
      v-model="showLightbox"
      :images="lightboxImages"
      :initial-index="lightboxIndex"
      @edit="openEditorFromLightbox"
    />
    <!-- 转发对话框 -->
    <contact-overview-dialog
      v-model="showForwardDialog"
      mode="forward"
      :exclude-uids="loginUser?.uid ? [loginUser.uid] : []"
      @confirm="handleForwardConfirm"
    ></contact-overview-dialog>
    <!-- 消息右键菜单 -->
    <div
      class="message-context-menu-anchor"
      :style="{ left: `${contextMenu.x}px`, top: `${contextMenu.y}px` }"
    >
      <v-menu
        v-model="contextMenu.show"
        activator="parent"
        location="bottom start"
        :close-on-content-click="true"
        min-width="120"
      >
        <div class="recall-context-menu">
          <div
            v-if="contextMenu.message && canReplyMessage(contextMenu.message)"
            class="recall-menu-item"
            @click="handleContextReply"
          >
            <v-icon
              icon="mdi-message-reply-text-outline"
              size="15"
              class="recall-menu-icon" />
            <span class="recall-menu-label">回复</span>
          </div>
          <div
            v-if="contextMenu.message && canForwardMessage(contextMenu.message)"
            class="recall-menu-item"
            @click="handleContextForward"
          >
            <v-icon
              icon="mdi-share"
              size="15"
              class="recall-menu-icon" />
            <span class="recall-menu-label">转发</span>
          </div>
          <div
            v-if="contextMenu.message && canRecall(contextMenu.message)"
            class="recall-menu-item"
            @click="recallContextMessage"
          >
            <v-icon
              icon="mdi-arrow-u-left-top-bold"
              size="15"
              class="recall-menu-icon" />
            <span class="recall-menu-label">撤回</span>
          </div>
        </div>
      </v-menu>
    </div>
  </div>
</template>

<script lang="ts" setup>
  import ConfirmPopover from '@/components/ConfirmPopover.vue'
import ContactOverviewDialog from '@/components/ContactOverviewDialog.vue'
import ImageLightbox, { type LightboxImage } from '@/components/ImageLightbox.vue'
import { useToast } from '@/composables/useToast'
import { MessageSegmentType, MessageStatus, SendStatus } from '@/enums/messageEnum'
import { UserEnum } from '@/enums/userEnum'
import messageService from '@/services/messageService'
import threadService from '@/services/threadService'
import { useLoginUserStore } from '@/stores/loginUserStore'
import { useSecondaryPanelStore, type PanelTab } from '@/stores/secondaryPanelStore'
import { useWebSocketStore } from '@/stores/websocketStore'
import type { ImageSegment, Message, MessageSegment } from '@/types/message'
import type { User } from '@/types/user'
import { resolveAvatarUrl } from '@/utils/avatarUtil'
import { trimBoundaryWhitespace } from '@/utils/mentionUtil'
import { buildThreadTitleSuffix, truncateThreadTitleName } from '@/utils/threadUtil'
import toolService from '@/utils/toolUtil'
import ChatInputArea from '@/views/chat/components/ChatInputArea.vue'
import MessageSegmentRenderer from '@/views/chat/components/MessageSegmentRenderer.vue'
import { useFileUpload } from '@/views/chat/composables/file/useFileUpload'
import { useUsers as useGroupUsers } from '@/views/chat/composables/group/useUsers'
import { useMessageDisplay } from '@/views/chat/composables/useMessageDisplay'
import { useMessageRecall } from '@/views/chat/composables/useMessageRecall'

  import { storeToRefs } from 'pinia'
import { computed, nextTick, onMounted, onUnmounted, ref, watch } from 'vue'
import { type VCardText } from 'vuetify/components'

  const props = defineProps<{ tab: PanelTab }>()

  const loginUserStore = useLoginUserStore()
  const { user: loginUser } = storeToRefs(loginUserStore)
  const websocketStore = useWebSocketStore()
  const panelStore = useSecondaryPanelStore()
  const toast = useToast()

  // 输入区组件引用（sendReply / useMessageRecall 均用到，须先声明）
  const chatInputAreaRef = ref<InstanceType<typeof ChatInputArea>>()

  const isGroupThread = computed(() => props.tab.chatType === 'group')
  const isActive = computed(() => panelStore.isTabActive(props.tab.key))

  /** 正在看本消息列：Tab 激活 ∧ 副面板有焦点（click 语义）。已读推进/红点亮灭均以此为准 */
  const watching = computed(() => isActive.value && panelStore.panelFocused)

  // ========== 根消息 ==========
  const root = ref<Message | null>(null)
  /** 根消息气泡显示门控：root 数据并发加载（用于校正标题/发送/撤回），但气泡推迟到翻到最顶部（hasMoreOlder 翻尽）才渲染 */
  const showRoot = ref(false)

  /** 头部主标题：仅会话名（根消息未加载前回退到 tab 标题，其已是纯会话名） */
  const headerTitle = computed(() => {
    if (root.value) {
      // 会话名超过 14 字截断省略，避免超长群组名把关注按钮顶出面板
      return truncateThreadTitleName(root.value.to.nickname, 14) || `消息列 ${root.value.id}`
    }
    return props.tab.title
  })

  // ========== 回复列表 ==========
  const replies = ref<Message[]>([])
  const { displayItems, replaceAll, appendMessage, prependMessages, updateMessage, notifyChange } =
    useMessageDisplay()
  const PAGE_SIZE = 20
  const hasMoreOlder = ref(true)
  const isLoadingOlder = ref(false)

  // ========== 输入草稿（每个消息列独立） ==========
  const messageInputs = ref<Record<string, string>>({})
  const threadUid = computed(() => `${props.tab.chatType}:${props.tab.threadId}`)
  const messageInput = computed({
    get: () => messageInputs.value[threadUid.value] || '',
    set: (value: string) => {
      messageInputs.value[threadUid.value] = value
    },
  })

  // ========== 广播到主会话勾选（每个消息列独立保持） ==========
  const broadcastReplies = ref<Record<string, boolean>>({})
  const broadcastReply = computed({
    get: () => broadcastReplies.value[threadUid.value] ?? false,
    set: (value: boolean) => {
      broadcastReplies.value[threadUid.value] = value
    },
  })

  // ========== 群成员（群聊消息列 @ 提及） ==========
  const { groupUsers, loadUserStatus } = useGroupUsers({
    groupUid: () => (isGroupThread.value ? root.value?.to.uid : undefined),
    loginUserUid: () => loginUser.value?.uid,
    showError: (error) => toast.error((error as Error)?.message || '群成员加载失败'),
  })
  const memberNameMap = computed<Record<string, string>>(() =>
    Object.fromEntries(groupUsers.value.map((u) => [u.uid, u.nickname || u.uid])),
  )

  // ========== 文件上传 ==========
  const {
    pendingFiles,
    uploading,
    uploadProgress,
    addPendingFiles,
    removePendingFile,
    uploadSingleFile,
    removeProcessedFiles,
  } = useFileUpload(
    () => root.value?.to,
    () => loginUser.value,
  )

  // ========== 关注状态 ==========
  const followed = ref(false)
  const followLoading = ref(false)

  const loadFollowStatus = async () => {
    try {
      followed.value = await threadService.getFollowStatus(props.tab.chatType, props.tab.threadId)
    } catch (error) {
      toast.error((error as Error)?.message || '关注状态加载失败')
    }
  }

  const handleFollowToggle = async () => {
    // 未关注时点击「关注」→ 直接关注；已关注由 ConfirmPopover 气泡确认后走 doUnfollow
    followLoading.value = true
    try {
      await threadService.follow(props.tab.chatType, props.tab.threadId)
      followed.value = true
    } catch (error) {
      toast.error((error as Error)?.message || '关注失败')
    } finally {
      followLoading.value = false
    }
  }

  const doUnfollow = async () => {
    followLoading.value = true
    try {
      await threadService.unfollow(props.tab.chatType, props.tab.threadId)
      followed.value = false
    } catch (error) {
      toast.error((error as Error)?.message || '取消关注失败')
    } finally {
      followLoading.value = false
    }
  }

  // ========== 加载回复与根消息（根消息数据并发拉取、气泡显示推迟：与主面板一致，先看最新回复，翻到最顶部后再显示根消息） ==========
  // 根消息加载去重：进行中的请求共享同一 Promise，并发调用（挂载 + 发送/撤回兜底）只发一次请求
  let rootLoadPromise: Promise<void> | null = null

  const doLoadRoot = async () => {
    try {
      const m = await messageService.getMessageById(props.tab.threadId, props.tab.chatType)
      // 根消息已被清理/会话已删 → 抛错走 catch 触发懒校验失败自动关 Tab
      if (!m) {
        throw new Error('消息列消息不存在')
      }
      root.value = m
      // 标题 = 会话名（超 5 字截断加省略号）+ 内容前缀（复用已加载的根消息 content，零额外请求；
      // 后缀单独存储，Tab 渲染时名称可收缩、后缀不被截断）
      const base = truncateThreadTitleName(m.to.nickname) || `消息列 ${m.id}`
      const suffix = buildThreadTitleSuffix(m.content ?? [])
      panelStore.setTabTitle(props.tab.key, base, suffix)
      if (isGroupThread.value) {
        loadUserStatus()
      }
      // 气泡渲染推迟到翻到最顶部：显示与视口恢复见 watch(hasMoreOlder) / watch([showRoot, root])
    } catch (error) {
      toast.error((error as Error)?.message || '消息列加载失败')
      // 懒校验失败（消息已被清理/会话已删）→ 自动关闭该 Tab（DB 同步删行）
      await panelStore.closeTab(props.tab.key)
    }
  }

  const loadRootMessage = () => {
    if (root.value) return Promise.resolve()
    if (!rootLoadPromise) {
      rootLoadPromise = doLoadRoot().finally(() => {
        rootLoadPromise = null
      })
    }
    return rootLoadPromise
  }

  /** 初次加载最新一批回复（uid 后端忽略，会话上下文按根消息推导，无需先加载根消息） */
  const loadReplies = async () => {
    try {
      const result = await messageService.getThreadReplies({
        uid: '',
        type: props.tab.chatType,
        rootId: props.tab.threadId,
        forward: false,
        limit: PAGE_SIZE,
      })
      replies.value = result.reverse()
      replaceAll(replies.value)
      if (replies.value.length < PAGE_SIZE) {
        hasMoreOlder.value = false
        // 回复不足一页 → 已是最早一批；根消息由 onMounted 并发加载，气泡显示门控由 watch(hasMoreOlder) 放开
      }
      scrollToBottom(false)
      // 新打开的消息列：挂载时 watching 已为 true 且 watch 不触发，回复加载完成后补一次已读推进
      if (watching.value) {
        markThreadRead()
      }
    } catch (error) {
      toast.error((error as Error)?.message || '回复加载失败')
    }
  }

  // ========== 已读推进 ==========
  // 上次成功推送的游标 id：游标未前进（无新回复）时跳过请求，避免聚焦/切 Tab 反复打接口。
  // 每次挂载从 0 开始：重新打开的 Tab 会补一次推进（游标以服务端 GREATEST 为准，重复写无副作用）
  let lastPushedReadId = 0

  const markThreadRead = () => {
    const last = [...replies.value].reverse().find((m) => m.id > 0)
    if (!last || last.id <= lastPushedReadId) return
    const targetId = last.id
    threadService
      .markRead(props.tab.chatType, props.tab.threadId, targetId)
      .then(() => {
        lastPushedReadId = targetId
      })
      .catch((e) => toast.error((e as Error)?.message || '已读状态同步失败'))
  }

  // 进入「正在看」时推进已读（红点由 store 的 activate/onPanelClick 清除）：
  // 覆盖 切 Tab 激活、面板失焦后重新点击面板 两种时机，各补一次
  watch(watching, (now) => {
    if (now) {
      markThreadRead()
    }
  })

  // ========== 输入框聚焦（主面板「回复」打开消息列后） ==========
  // 消费条件：聚焦请求指向本 Tab 且本 Tab 处于激活状态（已挂载的 Tab 激活/已激活时由本 watch 处理）
  const consumeFocusIfTargeted = () => {
    const pending = panelStore.pendingFocusInput
    if (pending && pending === props.tab.key && isActive.value) {
      panelStore.consumeFocusInput()
      nextTick(() => chatInputAreaRef.value?.focusInput())
    }
  }
  watch(() => panelStore.pendingFocusInput, consumeFocusIfTargeted)

  // ========== WebSocket 消息 ==========
  let unsubscribeMessage: (() => void) | null = null

  const handleThreadMessage = (message: Message) => {
    // 用户/群消息表各自独立自增 id 会碰撞，先按会话类型过滤，避免其他会话的撤回误伤本消息列消息
    if (message.to.type !== props.tab.chatType) return
    if (message.status === MessageStatus.RECALLED) {
      if (root.value && root.value.id === message.id) {
        root.value.status = MessageStatus.RECALLED
      }
      const existing = replies.value.find((m) => m.id === message.id)
      if (existing) {
        existing.status = MessageStatus.RECALLED
        // 撤回 DTO 无 uid，且他人回复（HTTP 加载）也无 uid → 用 id 兜底匹配刷新
        notifyChange(existing)
      }
      return
    }
    // 只处理本消息列的回复
    if (message.threadId !== props.tab.threadId || message.to.type !== props.tab.chatType) {
      return
    }
    const existing = replies.value.find((m) => m.uid === message.uid)
    if (existing) {
      existing.id = message.id
      existing.timestamp = message.timestamp
      existing.content = message.content
      existing.sendStatus = SendStatus.SEND_SUCCESS
      updateMessage(existing)
      if (isUserNearBottom.value) {
        scrollToBottom(false)
      }
    } else {
      replies.value.push(message)
      appendMessage(message)
      if (isUserNearBottom.value) {
        scrollToBottom()
      }
    }
    if (watching.value) {
      markThreadRead()
    } else {
      // 未在看（未激活 / 激活但面板无焦点）：点亮红点提醒
      panelStore.markUnread(props.tab.key)
    }
  }

  // ========== 发送回复 ==========
  const sendReply = async () => {
    // 根消息尚未加载（初次打开未翻到最顶部）：发送前补加载（兼做懒校验，失败已自动关 Tab）
    if (!root.value) {
      await loadRootMessage()
    }
    if (!root.value) return
    const inputSegments = chatInputAreaRef.value?.getSegments() ?? []
    const rawText = chatInputAreaRef.value?.getText() ?? ''
    const hasText = rawText.trim().length > 0
    const hasFiles = pendingFiles.value.length > 0
    if (!hasText && !hasFiles) return

    const segments: MessageSegment[] = []
    if (hasFiles) {
      uploading.value = true
      uploadProgress.value = 0
      const processed: number[] = []
      let uploadError: string | null = null
      for (let i = 0; i < pendingFiles.value.length; i++) {
        try {
          uploadProgress.value = 0
          const result = await uploadSingleFile(pendingFiles.value[i])
          segments.push(result.segment)
          processed.push(i)
        } catch (e) {
          uploadError = (e as Error)?.message
          break
        }
      }
      removeProcessedFiles(processed)
      uploading.value = false
      uploadProgress.value = 0
      if (processed.length === 0 && hasFiles) {
        toast.error(uploadError || '文件上传失败，请重试')
        return
      }
    }
    if (hasText) {
      const textSegments = trimBoundaryWhitespace(inputSegments)
      if (textSegments.length > 0) {
        segments.push(...textSegments)
      }
    }
    if (segments.length === 0) return

    const message: Message = {
      id: 0,
      uid: toolService.getUuid(),
      from: loginUser.value!,
      to: root.value.to,
      content: segments,
      threadId: root.value.id,
      broadcast: broadcastReply.value,
      timestamp: Date.now(),
      sendStatus: SendStatus.SENDING,
    }
    replies.value.push(message)
    appendMessage(message)
    messageInput.value = ''
    chatInputAreaRef.value?.clearContent()
    scrollToBottom()
    isUserNearBottom.value = true
    try {
      await websocketStore.sendMessage(message)
      // 发送回复后自动成为关注者（后端 upsert），本地同步按钮状态
      followed.value = true
    } catch (e) {
      toast.error(e instanceof Error ? e.message : '回复发送失败')
    }
  }

  // ========== 右键菜单（回复=聚焦输入框；转发/撤回复用主面板逻辑） ==========
  const contextMenu = ref<{ show: boolean; x: number; y: number; message: Message | null }>({
    show: false,
    x: 0,
    y: 0,
    message: null,
  })

  // ========== 撤回（复用 composable） ==========
  const { canRecall, recallMessage: doRecall } = useMessageRecall({
    loginUser: () => loginUser.value,
    peerUser: () => root.value?.to,
    editor: () => chatInputAreaRef.value?.editor,
    memberNameMap: () => memberNameMap.value,
    addPendingFiles,
    sendRecallRequest: (payload) => websocketStore.sendRecallRequest(payload),
  })

  const canReplyMessage = (message: Message | null) => !!message && message.id > 0
  const canForwardMessage = (message: Message | null) =>
    !!message && message.id > 0 && message.status !== 1

  const openMessageContextMenu = (event: MouseEvent, message: Message) => {
    const hasAnyAction =
      canReplyMessage(message) || canForwardMessage(message) || canRecall(message)
    if (!hasAnyAction) {
      if (message.sendStatus === SendStatus.SENDING) {
        toast.info('消息发送中，请稍后再试')
      } else if (message.sendStatus === SendStatus.SEND_FAIL) {
        toast.info('消息发送失败，无法操作')
      }
      return
    }
    contextMenu.value = { show: false, x: event.clientX, y: event.clientY, message }
    nextTick(() => {
      contextMenu.value.show = true
    })
  }

  const handleContextReply = () => {
    contextMenu.value.show = false
    nextTick(() => chatInputAreaRef.value?.focusInput())
  }

  const handleGlobalWheel = () => {
    if (contextMenu.value.show) {
      contextMenu.value.show = false
    }
  }

  const recallContextMessage = async () => {
    if (contextMenu.value.message && canRecall(contextMenu.value.message)) {
      // 撤回请求需要会话对方信息（root.to）：根消息未加载时补加载
      if (!root.value) {
        await loadRootMessage()
      }
      if (root.value) {
        doRecall(contextMenu.value.message)
      }
    }
    contextMenu.value.show = false
  }

  // ========== 转发 ==========
  const showForwardDialog = ref(false)
  const forwardingMessage = ref<Message | null>(null)

  const handleContextForward = () => {
    const message = contextMenu.value.message
    contextMenu.value.show = false
    if (!canForwardMessage(message)) {
      toast.info('该消息暂不可转发')
      return
    }
    forwardingMessage.value = message
    showForwardDialog.value = true
  }

  const handleForwardConfirm = async (targets: User[]) => {
    const original = forwardingMessage.value
    forwardingMessage.value = null
    if (!original || !loginUser.value || targets.length === 0) {
      return
    }
    let successCount = 0
    for (const target of targets) {
      try {
        const forwarded: Message = {
          id: 0,
          uid: toolService.getUuid(),
          from: loginUser.value,
          to: target,
          content: original.content,
          timestamp: Date.now(),
          sendStatus: SendStatus.SENDING,
        }
        await websocketStore.sendMessage(forwarded)
        successCount++
      } catch (error) {
        console.error('转发失败', error)
      }
    }
    if (successCount > 0) {
      toast.success(`已转发给 ${successCount} 个会话`)
    } else {
      toast.error('转发失败，请重试')
    }
  }

  // ========== 图片灯箱 ==========
  const showLightbox = ref(false)
  const lightboxImages = ref<LightboxImage[]>([])
  const lightboxIndex = ref(0)

  const collectAllImageEntries = (): LightboxImage[] => {
    const entries: LightboxImage[] = []
    const all = [...(root.value ? [root.value] : []), ...replies.value]
    for (const m of all) {
      const imageSegs = (m.content ?? []).filter(
        (s) => s.type === MessageSegmentType.IMAGE && s.url,
      ) as ImageSegment[]
      for (const seg of imageSegs) {
        entries.push({ message: m, segment: seg })
      }
    }
    return entries
  }

  const openLightboxBySegment = (message: Message, fileUid: string) => {
    const allEntries = collectAllImageEntries()
    if (allEntries.length === 0) return
    let idx = allEntries.findIndex((e) => e.segment.fileUid === fileUid)
    if (idx < 0) {
      idx = allEntries.findIndex(
        (e) =>
          (message.uid && e.message.uid === message.uid) ||
          (message.id > 0 && e.message.id === message.id),
      )
    }
    lightboxImages.value = allEntries
    lightboxIndex.value = idx >= 0 ? idx : 0
    showLightbox.value = true
  }

  const openRootLightbox = (fileUid: string) => {
    if (!root.value) return
    openLightboxBySegment(root.value, fileUid)
  }

  const openEditorFromLightbox = (_message: Message, seg: ImageSegment) => {
    if (!seg?.url) return
    showLightbox.value = false
    chatInputAreaRef.value?.openEditor(seg.url, seg.fileName ?? 'unknown')
  }

  // ========== 滚动与分页 ==========
  const messageListContainerRef = ref<VCardText>()
  const SCROLL_THRESHOLD = 50
  const isUserNearBottom = ref(true)
  let scrollTimer: ReturnType<typeof setTimeout> | null = null

  const handleScroll = () => {
    const container = messageListContainerRef.value?.$el as HTMLDivElement
    if (container) {
      isUserNearBottom.value =
        container.scrollTop + container.clientHeight >= container.scrollHeight - SCROLL_THRESHOLD
    }
    if (scrollTimer) return
    scrollTimer = setTimeout(() => {
      scrollTimer = null
      const c = messageListContainerRef.value?.$el as HTMLDivElement
      if (!c) return
      if (c.scrollTop <= SCROLL_THRESHOLD) {
        loadOlderMessages()
      }
    }, 350)
  }

  const scrollToBottom = (animate: boolean = true) => {
    nextTick(() => {
      const scrollContainer = messageListContainerRef.value?.$el as HTMLDivElement
      scrollContainer?.scrollTo({
        top: scrollContainer.scrollHeight,
        behavior: animate ? 'smooth' : 'auto',
      })
    })
  }

  const getOldestReplyId = (): number | null => {
    for (const m of replies.value) {
      if (m.id > 0) return m.id
    }
    return null
  }

  // ========== 根消息气泡显示（推迟到翻到最顶部） ==========
  // root 数据在挂载时即并发加载（校正标题/供发送撤回），气泡不随其渲染；
  // hasMoreOlder 翻尽（翻到最顶部）才放开显示门控。记录插入前容器高度，
  // watch 在 root 与 showRoot 都就绪后渲染，并按视口位置恢复不跳动
  let rootInsertionPrevHeight = 0

  watch(hasMoreOlder, (more) => {
    if (!more) {
      const c = messageListContainerRef.value?.$el as HTMLDivElement
      if (c) rootInsertionPrevHeight = c.scrollHeight
      showRoot.value = true
    }
  })

  watch([showRoot, root], ([s, r]) => {
    if (!s || !r) return
    nextTick(() => {
      const c = messageListContainerRef.value?.$el as HTMLDivElement
      if (!c) return
      // 视口在底部（初次不足一页，正在看最新回复）→ 维持底部；在顶部（翻到底）→ 按高度差恢复，内容不跳
      c.scrollTop = isUserNearBottom.value
        ? c.scrollHeight
        : c.scrollHeight - rootInsertionPrevHeight
    })
  })

  const loadOlderMessages = async () => {
    if (isLoadingOlder.value || !hasMoreOlder.value) return
    const anchorId = getOldestReplyId()
    isLoadingOlder.value = true
    try {
      const older = await messageService.getThreadReplies({
        uid: '',
        type: props.tab.chatType,
        rootId: props.tab.threadId,
        anchorId: anchorId,
        forward: false,
        limit: PAGE_SIZE,
      })
      if (older.length < PAGE_SIZE) {
        hasMoreOlder.value = false
      }
      if (older.length > 0) {
        const container = messageListContainerRef.value?.$el as HTMLDivElement
        const prevScrollHeight = container?.scrollHeight || 0
        const ascending = older.reverse()
        replies.value = [...ascending, ...replies.value]
        prependMessages(ascending)
        await nextTick()
        if (container) {
          container.scrollTop = container.scrollHeight - prevScrollHeight
        }
      }
      // 已翻到最顶部（没有更早回复）：根消息已由 onMounted 并发加载，
      // 气泡显示由 watch(hasMoreOlder) 放开；期间 isLoadingOlder 保持，
      // 完成后顶部状态由「消息加载中...」切换为「消息列开始」
    } catch (error) {
      toast.error((error as Error)?.message || '加载更早回复失败')
    } finally {
      isLoadingOlder.value = false
    }
  }

  const handleImageLoaded = () => {
    if (!isUserNearBottom.value) return
    scrollToBottom(false)
  }

  // ========== 生命周期 ==========
  onMounted(() => {
    loadFollowStatus()
    // 回复与根消息并发拉取：回复立即显示；根消息用于校正标题/发送/撤回等，
    // 气泡推迟到翻到最顶部（hasMoreOlder 翻尽）才渲染
    loadReplies()
    loadRootMessage()
    unsubscribeMessage = websocketStore.subscribeMessage(handleThreadMessage)
    document.addEventListener('wheel', handleGlobalWheel, { passive: true })
    // 新挂载的 Tab：openThread({focus:true}) 的聚焦请求可能发生在挂载之前（watch 不触发），
    // 这里补一次消费（仅当请求指向本 Tab 且本 Tab 激活）
    consumeFocusIfTargeted()
  })

  onUnmounted(() => {
    if (unsubscribeMessage) {
      unsubscribeMessage()
      unsubscribeMessage = null
    }
    if (scrollTimer) {
      clearTimeout(scrollTimer)
      scrollTimer = null
    }
    document.removeEventListener('wheel', handleGlobalWheel)
  })
</script>

<style scoped>
  .message-context-menu-anchor {
    position: fixed;
    width: 0;
    height: 0;
    z-index: 3000;
    pointer-events: none;
  }
  .message-context-menu-anchor :deep(.v-overlay__content) {
    pointer-events: auto;
  }
  .message-card {
    font-size: 15px;
    border-radius: 12px;
  }
  .message-sent {
    background-color: #e3fded;
    max-width: 45%;
    width: fit-content;
    margin-left: auto;
  }
  .message-received {
    background-color: #f5f5f5;
    max-width: 45%;
    width: fit-content;
  }
  .message-col {
    min-width: 0;
  }
  .rotating {
    animation: rotate 1.5s linear infinite;
  }
  @keyframes rotate {
    from {
      transform: rotate(0deg);
    }
    to {
      transform: rotate(360deg);
    }
  }
  .date-separator-text {
    font-size: 12px;
    color: #999;
    background-color: #f0f0f0;
    padding: 4px 12px;
    border-radius: 4px;
  }
  .loading-indicator-text {
    font-style: italic;
    color: #bbb;
    font-size: 12px;
    user-select: none;
  }
  .recalled-card {
    opacity: 0.65;
    border-radius: 8px;
    border: 1px dashed #ccc !important;
    background-color: #f5f5f5 !important;
  }
  .recall-context-menu {
    background: rgb(var(--v-theme-surface));
    border: 1px solid rgba(var(--v-theme-on-surface), 0.12);
    border-radius: 6px;
    padding: 4px 0;
    box-shadow: 0 2px 8px rgba(0, 0, 0, 0.12);
    min-width: 160px;
  }
  .recall-menu-item {
    display: flex;
    align-items: center;
    gap: 8px;
    padding: 4px 12px;
    cursor: pointer;
    user-select: none;
  }
  .recall-menu-item:hover {
    background: rgba(var(--v-theme-on-surface), 0.06);
  }
  .recall-menu-icon {
    color: rgba(var(--v-theme-on-surface), 0.6);
    flex-shrink: 0;
  }
  .recall-menu-label {
    font-size: 13px;
    color: rgba(var(--v-theme-on-surface), 0.85);
    flex: 1;
  }

  /* ===== 黑天模式：硬编码浅色覆盖为暗色，保证黑底上可读 ===== */
  .v-theme--dark .message-sent {
    background-color: rgba(76, 175, 80, 0.18);
  }
  .v-theme--dark .message-received {
    background-color: rgba(255, 255, 255, 0.08);
  }
  .v-theme--dark .date-separator-text {
    color: rgba(255, 255, 255, 0.55);
    background-color: rgba(255, 255, 255, 0.08);
  }
  .v-theme--dark .loading-indicator-text {
    color: rgba(255, 255, 255, 0.45);
  }
  .v-theme--dark .recalled-card {
    border: 1px dashed rgba(255, 255, 255, 0.3) !important;
    background-color: rgba(255, 255, 255, 0.06) !important;
  }
</style>
