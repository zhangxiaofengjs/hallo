<template>
  <!-- 单根 div：父级 v-list-item 包裹（根消息/回复/通知分支差异留在面板侧） -->
  <div>
    <!-- 已撤回的消息 -->
    <div v-if="message.status === MessageStatus.RECALLED" class="d-flex flex-column align-center">
      <v-card
        flat
        class="recalled-card"
        style="max-width: fit-content"
        @contextmenu.prevent="handleContextMenu"
      >
        <v-card-text class="py-1 px-3 text-caption text-grey text-center">
          <template v-if="message.from.uid === loginUser?.uid">
            你撤回了一条消息
            <span
              v-if="reEditCapable"
              class="recalled-reedit-link"
              @click="emit('re-edit', message)"
            >
              重新编辑
            </span>
          </template>
          <template v-else-if="message.to.type === UserEnum.GROUP">
            {{ message.from.nickname }} 撤回了一条消息
          </template>
          <template v-else>对方撤回了一条消息</template>
        </v-card-text>
      </v-card>
      <div
        v-if="!hideThreadCount && (message.replyCount ?? 0) > 0"
        class="thread-count-row"
        @click="openThread"
      >
        <div class="thread-count-avatars">
          <v-avatar
            v-for="(p, i) in (message.threadParticipants ?? []).slice(0, 3)"
            :key="p.uid"
            :color="toolService.getAvatarColor(p.uid)"
            :text="p.nickname?.substring(0, 1) || ''"
            :image="resolveAvatarUrl(p.avatar)"
            size="20"
            class="thread-count-avatar"
            :style="{ marginLeft: i > 0 ? '-8px' : '0' }"
          />
        </div>
        <!-- 有未读（关注者视角，服务端计算）→ 红点 + 「有新回复」；否则显示回复数 -->
        <template v-if="message.threadUnread">
          <span class="thread-unread-dot"></span>
          <span class="thread-count-text thread-unread-text">有新回复</span>
        </template>
        <span v-else class="thread-count-text">{{ message.replyCount }} 条回复</span>
      </div>
    </div>
    <!-- 自己发送的消息（右对齐） -->
    <div
      v-else-if="message.from.uid === loginUser?.uid"
      class="d-flex align-start justify-end message-row"
    >
      <div class="d-flex flex-column align-end flex-grow-1 message-col">
        <div class="message-time-row">
          <span class="message-name">{{ message.from.nickname }}</span>
          <span class="message-time">{{ formatMessageTime(message.timestamp, true) }}</span>
        </div>
        <!-- 公告消息（可点击） -->
        <v-card
          v-if="announcementSegment"
          flat
          class="message-card message-sent h-scrollbar"
          :class="announcementCardClass(message)"
          @click="handleAnnouncementClick"
          @contextmenu.prevent
          :ripple="false"
        >
          <v-card-text class="pt-2 pl-3 pr-3 pb-2">
            <GroupAnnouncementMessageCard
              :key="`ann-${message.uid || message.id}-${announcementSegment?.deleted ?? 0}`"
              :message="message"
            />
          </v-card-text>
        </v-card>
        <!-- 普通消息 -->
        <v-card
          v-else
          flat
          class="message-card message-sent h-scrollbar"
          @contextmenu.prevent="handleContextMenu"
        >
          <v-card-text class="pt-2 pl-3 pr-3 pb-2">
            <MessageSegmentRenderer
              :segments="message.content ?? []"
              :member-name-map="memberNameMap"
              @lightbox="(imageKey: string) => emit('lightbox', message, imageKey)"
              @image-loaded="() => emit('image-loaded')"
            >
              <template v-if="message.sendStatus !== undefined" #trailing>
                <v-icon
                  :icon="
                    message.sendStatus === SendStatus.SENDING
                      ? 'mdi-sync'
                      : message.sendStatus === SendStatus.SEND_SUCCESS
                        ? 'mdi-check-circle'
                        : 'mdi-close-circle'
                  "
                  :class="{ rotating: message.sendStatus === SendStatus.SENDING }"
                  color="grey-lighten-1"
                  size="x-small"
                />
              </template>
            </MessageSegmentRenderer>
          </v-card-text>
        </v-card>
        <div
          v-if="!hideThreadCount && (message.replyCount ?? 0) > 0"
          class="thread-count-row"
          @click="openThread"
        >
          <div class="thread-count-avatars">
            <v-avatar
              v-for="(p, i) in (message.threadParticipants ?? []).slice(0, 3)"
              :key="p.uid"
              :color="toolService.getAvatarColor(p.uid)"
              :text="p.nickname?.substring(0, 1) || ''"
              :image="resolveAvatarUrl(p.avatar)"
              size="20"
              class="thread-count-avatar"
              :style="{ marginLeft: i > 0 ? '-8px' : '0' }"
            />
          </div>
          <!-- 有未读（关注者视角，服务端计算）→ 红点 + 「有新回复」；否则显示回复数 -->
        <template v-if="message.threadUnread">
          <span class="thread-unread-dot"></span>
          <span class="thread-count-text thread-unread-text">有新回复</span>
        </template>
        <span v-else class="thread-count-text">{{ message.replyCount }} 条回复</span>
        </div>
      </div>
      <div class="pl-2">
        <v-avatar
          :color="toolService.getAvatarColor(message.from.uid)"
          :text="message.from.nickname?.substring(0, 1) || ''"
          :image="resolveAvatarUrl(loginUser?.avatar)"
          size="33"
          class="text-h6"
        ></v-avatar>
      </div>
    </div>
    <!-- 对方发送的消息（左对齐） -->
    <div v-else class="d-flex align-start message-row">
      <div class="pr-2">
        <v-avatar
          :color="toolService.getAvatarColor(message.from.uid)"
          :text="message.from.nickname?.substring(0, 1) || ''"
          :image="resolveAvatarUrl(message.from.avatar)"
          size="33"
          class="text-h6"
        ></v-avatar>
      </div>
      <div class="d-flex flex-column align-start flex-grow-1 message-col">
        <!-- 顶部信息行：显示发送者昵称和时间 -->
        <div class="message-time-row">
          <span class="message-name">{{ message.from.nickname }}</span>
          <span class="message-time">{{ formatMessageTime(message.timestamp, true) }}</span>
        </div>
        <!-- 公告消息（可点击） -->
        <v-card
          v-if="announcementSegment"
          flat
          class="message-card message-received h-scrollbar"
          :class="announcementCardClass(message)"
          @click="handleAnnouncementClick"
          @contextmenu.prevent
          :ripple="false"
        >
          <v-card-text class="pt-2 pl-3 pr-3 pb-2">
            <GroupAnnouncementMessageCard
              :key="`ann-${message.uid || message.id}-${announcementSegment?.deleted ?? 0}`"
              :message="message"
            />
          </v-card-text>
        </v-card>
        <!-- 普通消息 -->
        <v-card
          v-else
          flat
          class="message-card message-received h-scrollbar"
          @contextmenu.prevent="handleContextMenu"
        >
          <v-card-text class="pt-2 pl-3 pr-3 pb-2">
            <MessageSegmentRenderer
              :segments="message.content ?? []"
              :member-name-map="memberNameMap"
              :thinking="isStreamingBubble"
              @lightbox="(imageKey: string) => emit('lightbox', message, imageKey)"
              @image-loaded="() => emit('image-loaded')"
            />
          </v-card-text>
        </v-card>
        <div
          v-if="!hideThreadCount && (message.replyCount ?? 0) > 0"
          class="thread-count-row"
          @click="openThread"
        >
          <div class="thread-count-avatars">
            <v-avatar
              v-for="(p, i) in (message.threadParticipants ?? []).slice(0, 3)"
              :key="p.uid"
              :color="toolService.getAvatarColor(p.uid)"
              :text="p.nickname?.substring(0, 1) || ''"
              :image="resolveAvatarUrl(p.avatar)"
              size="20"
              class="thread-count-avatar"
              :style="{ marginLeft: i > 0 ? '-8px' : '0' }"
            />
          </div>
          <!-- 有未读（关注者视角，服务端计算）→ 红点 + 「有新回复」；否则显示回复数 -->
        <template v-if="message.threadUnread">
          <span class="thread-unread-dot"></span>
          <span class="thread-count-text thread-unread-text">有新回复</span>
        </template>
        <span v-else class="thread-count-text">{{ message.replyCount }} 条回复</span>
        </div>
      </div>
    </div>

    <!-- 消息右键菜单（子组件：定位锚点 + v-menu，open() 由三个气泡的 @contextmenu 触发） -->
    <MessageContextMenu
      ref="contextMenuRef"
      :message="message"
      :recall-capable="recallCapable"
      @reply="emit('reply', $event)"
      @forward="emit('forward', $event)"
      @recall="emit('recall', $event)"
    />
  </div>
</template>

<script lang="ts" setup>
  import { MessageStatus, SendStatus } from '@/enums/messageEnum'
  import { UserEnum } from '@/enums/userEnum'
  import { useLoginUserStore } from '@/stores/loginUserStore'
  import { useSecondaryPanelStore } from '@/stores/secondaryPanelStore'
  import type { Message } from '@/types/message'
  import { announcementCardClass, getAnnouncementSystemSegment } from '@/utils/announcementUtil'
  import { resolveAvatarUrl } from '@/utils/avatarUtil'
  import { formatMessageTime } from '@/utils/chatTimeUtil'
  import toolService from '@/utils/toolUtil'
  import GroupAnnouncementMessageCard from '@/views/chat/components/message/MessageList/MessageItem/AnnouncementMessageCard.vue'
  import MessageContextMenu from '@/views/chat/components/message/MessageList/MessageItem/MessageContextMenu.vue'
  import MessageSegmentRenderer from '@/views/chat/components/message/MessageList/MessageItem/MessageSegmentRenderer.vue'
  import { storeToRefs } from 'pinia'
  import { computed, ref } from 'vue'

  const props = withDefaults(
    defineProps<{
      message: Message
      /** 是否群聊（决定对方消息是否显示昵称行） */
      isGroup: boolean
      /** 群成员 uid → 昵称 映射（渲染 @ 时把历史消息的 uid 解析回昵称） */
      memberNameMap?: Record<string, string>
      /** 右键菜单「撤回」是否可用（面板用 useMessageRecall.canRecall 计算） */
      recallCapable?: boolean
      /** 已撤回卡片是否显示「重新编辑」链接 */
      reEditCapable?: boolean
      /** 隐藏回复数行（thread 面板不渲染回复数） */
      hideThreadCount?: boolean
    }>(),
    {
      memberNameMap: () => ({}),
      recallCapable: false,
      reEditCapable: false,
      hideThreadCount: false,
    }
  )

  const emit = defineEmits<{
    forward: [message: Message]
    recall: [message: Message]
    're-edit': [message: Message]
    /** 面板级差异：主面板 = 打开 thread 聚焦输入框；thread 面板 = 聚焦本面板输入框 */
    reply: [message: Message]
    /** imageKey 用于灯箱定位：IMAGE 段传 fileUid、markdown 内嵌图传 <img> src；message 兜底定位 */
    lightbox: [message: Message, imageKey: string]
    'announcement-click': [announcementId: number]
    'image-loaded': []
  }>()

  const loginUserStore = useLoginUserStore()
  const { user: loginUser } = storeToRefs(loginUserStore)
  const secondaryPanelStore = useSecondaryPanelStore()

  // 公告消息片段（决定气泡是否走可点击的公告样式）
  const announcementSegment = computed(() => getAnnouncementSystemSegment(props.message))

  // AI 流式思考态气泡（uid 以 stream- 前缀标识）：内容末尾显示三点动画
  const isStreamingBubble = computed(() => (props.message.uid ?? '').startsWith('stream-'))

  /** 点击公告卡片 → 打开公告详情（已删除的不发射） */
  const handleAnnouncementClick = () => {
    const seg = announcementSegment.value
    if (!seg || seg.deleted === 1 || !seg.announcementId) return
    emit('announcement-click', seg.announcementId)
  }

  // ========== 右键菜单 ==========
  const contextMenuRef = ref<InstanceType<typeof MessageContextMenu> | null>(null)

  /** 气泡 @contextmenu → 交给子菜单组件（内部自行判断可操作性并定位打开） */
  const handleContextMenu = (event: MouseEvent) => {
    contextMenuRef.value?.open(event)
  }

  // 点击「n 条回复 / 有新回复」行打开消息列 Tab（广播回复的 threadId 指向根消息列），
  // 激活后聚焦副面板输入框（pendingFocusInput 由对应 ThreadPanelView 消费）
  const openThread = () => {
    secondaryPanelStore.openThread(props.message, { focus: true })
  }
</script>

<style scoped>
  .message-col {
    min-width: 0;
  }

  .message-card {
    /* 气泡内字体统一 15px，子元素（@ 标签等）通过继承生效 */
    font-size: 15px;
    border-radius: 12px;
    max-height: 550px;
    overflow-y: auto;
  }
  .message-sent {
    /* 自己的气泡：浅主题色底（随主题色联动），文字继承 on-surface 深色 */
    background-color: rgba(var(--v-theme-primary), 0.12);
    max-width: 45%;
    width: fit-content;
    margin-left: auto;
  }
  .message-received {
    background-color: #f5f5f5;
    max-width: 45%;
    width: fit-content;
  }

  /* 每条消息顶部的信息行：显示发送者昵称和时间 */
  .message-time-row {
    display: flex;
    align-items: center;
    gap: 6px;
    margin-bottom: 2px;
    font-size: 12px;
    line-height: 16px;
    white-space: nowrap;
  }
  .message-name {
    color: rgba(var(--v-theme-on-surface), 0.4);
    font-size: 12px;
    font-weight: 400;
    line-height: 16px;
  }
  .message-time {
    color: rgba(var(--v-theme-on-surface), 0.4);
    user-select: none;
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

  .recalled-card {
    opacity: 0.65;
    border-radius: 8px;
    border: 1px dashed #ccc !important;
    background-color: #f5f5f5 !important;
  }

  .recalled-reedit-link {
    color: rgb(var(--v-theme-primary));
    cursor: pointer;
    margin-left: 8px;
  }

  .recalled-reedit-link:hover {
    filter: brightness(0.85);
    text-decoration: underline;
  }

  /* 公告消息气泡：比普通消息更宽（公告内容通常较长），可点击查看详情 */
  .message-card.announcement-bubble {
    max-width: 70%;
    cursor: pointer;
  }

  .announcement-bubble--deleted {
    opacity: 0.55;
    cursor: default !important;
  }

  .thread-count-row {
    display: flex;
    align-items: center;
    gap: 6px;
    margin-top: 4px;
    padding: 2px 8px 2px 0;
    border-radius: 10px;
    cursor: pointer;
    font-size: 12px;
    color: rgba(var(--v-theme-on-surface), 0.6);
    width: fit-content;
  }
  .thread-count-row:hover {
    background: rgba(var(--v-theme-on-surface), 0.06);
    color: rgb(var(--v-theme-primary));
  }
  .thread-count-avatars {
    display: flex;
    align-items: center;
    padding-left: 8px;
  }
  .thread-count-avatar {
    border: 1px solid rgb(var(--v-theme-surface));
  }
  .thread-count-text {
    white-space: nowrap;
  }
  /* 「有新回复」未读提示：红点 + error 色文字（与 Tab 未读色带同色系）*/
  .thread-unread-dot {
    width: 8px;
    height: 8px;
    border-radius: 50%;
    background: rgb(var(--v-theme-error));
    flex-shrink: 0;
  }
  .thread-unread-text {
    color: rgb(var(--v-theme-error));
    font-weight: 500;
  }

  /* ===== 黑天模式：硬编码浅色覆盖为暗色，保证黑底上可读 ===== */
  .v-theme--dark .message-sent {
    /* 黑天模式下自己的气泡不再用主题色，与对方气泡一致的暗色底 */
    background-color: rgba(255, 255, 255, 0.08);
  }
  .v-theme--dark .message-received {
    background-color: rgba(255, 255, 255, 0.08);
  }
  .v-theme--dark .recalled-card {
    border: 1px dashed rgba(255, 255, 255, 0.3) !important;
    background-color: rgba(255, 255, 255, 0.06) !important;
  }
</style>
