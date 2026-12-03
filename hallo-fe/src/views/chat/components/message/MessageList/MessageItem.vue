<template>
  <!-- 普通消息：自己右对齐、对方左对齐。-->
  <div
    class="d-flex align-start message-row"
    :class="{ 'message-row--sent': isSelf }"
    @mouseenter="isHovered = true"
    @mouseleave="isHovered = false"
  >
    <div :class="isSelf ? 'pl-2' : 'pr-2'">
      <Avatar
        :text="message.from.nickname"
        :avatar="avatarSrc"
        size="33"
        class="text-h6 message-avatar"
        @click="openUserCard"
      />
    </div>
    <div
      class="d-flex flex-column flex-grow-1 message-col"
      :class="isSelf ? 'align-end' : 'align-start'"
    >
      <!-- 顶部信息行：发送状态 + 发送者昵称 + 时间 -->
      <MessageHeaderView :message="message" />
      <div class="bubble-row">
        <!-- 表情添加按钮：对方消息靠 row-reverse 换到气泡右侧（自己消息在左侧） -->
        <MessageReactionBtn
          :show="isHovered && !isRecalled"
          :message="message"
          @open="onOpenReaction"
        />
        <!-- 消息气泡：公告/签到可点击，普通走右键菜单（内容在内部按段类型分支） -->
        <v-card
          flat
          class="message-card h-scrollbar"
          :class="isSelf ? 'message-sent' : 'message-received'"
          :ripple="false"
          @contextmenu.prevent="onContextmenu"
        >
          <v-card-text class="pt-2 pl-3 pr-3 pb-2">
            <MessageSegments :message="message" />
          </v-card-text>
        </v-card>
      </div>
      <!-- 已撤回：内容已不可交互，不再展示回复数/表情/签到计数 -->
      <MessageFooterView v-if="!isRecalled" :message="message" :mode="mode" />
    </div>
  </div>
</template>

<script lang="ts" setup>
  import Avatar from '@/components/Avatar.vue'
  import { MessageStatus } from '@/enums/messageEnum'
  import { UserEnum } from '@/enums/userEnum'
  import { useLoginUserStore } from '@/stores/loginUserStore'
  import { useUserCardStore } from '@/stores/userCardStore'
  import type { Message } from '@/types/message'
  import MessageFooterView from '@/views/chat/components/message/MessageList/MessageItem/MessageFooterView.vue'
  import MessageHeaderView from '@/views/chat/components/message/MessageList/MessageItem/MessageHeaderView.vue'
  import MessageReactionBtn from '@/views/chat/components/message/MessageList/MessageItem/MessageReactionBtn.vue'
  import MessageSegments from '@/views/chat/components/message/MessageList/MessageItem/MessageSegments.vue'
  import type { SessionMode } from '@/views/chat/types/session'
  import { storeToRefs } from 'pinia'
  import { computed, ref } from 'vue'

  const props = withDefaults(
    defineProps<{
      message: Message
      /** 当前会话类型（群聊里点他人头像按群成员来源打开名片） */
      chatType: UserEnum
      /** 所在面板：main = 主聊天面板，thread = 消息列（不渲染回复数行） */
      mode?: SessionMode
    }>(),
    {
      mode: 'main',
    }
  )

  const emit = defineEmits<{
    /** 气泡右键：把消息交给 MessageList 上的共享右键菜单定位打开（内部自行判断可操作性） */
    'open-context-menu': [message: Message, event: MouseEvent]
    /** 表情按钮：把消息与锚点交给 MessageList 打开共享表情选择器 */
    'open-reaction': [message: Message, anchorEl: HTMLElement]
  }>()

  const loginUserStore = useLoginUserStore()
  const { user: loginUser } = storeToRefs(loginUserStore)
  const userCardStore = useUserCardStore()

  /** 是否自己发送的消息（决定左右布局与气泡配色） */
  const isSelf = computed(() => props.message.from.uid === loginUser.value?.uid)

  /** 已撤回：气泡外壳照常，只是内容换成撤回提示，且不提供任何消息交互 */
  const isRecalled = computed(() => props.message.status === MessageStatus.RECALLED)

  /** 头像：自己用登录态头像（改资料后即时生效），他人用消息里携带的头像 */
  const avatarSrc = computed(() =>
    isSelf.value ? loginUser.value?.avatar : props.message.from.avatar
  )

  /** 点击头像 → 用户名片：自己按单聊来源，群聊里的他人按群成员来源 */
  const openUserCard = () => {
    userCardStore.open(
      props.message.from,
      !isSelf.value && props.chatType === UserEnum.GROUP ? 'group' : 'dm'
    )
  }

  // 鼠标悬停消息时显示气泡侧边表情添加按钮（默认隐藏，避免常驻图标杂乱）
  const isHovered = ref(false)

  const onContextmenu = (event: MouseEvent) => {
    emit('open-context-menu', props.message, event)
  }

  const onOpenReaction = (message: Message, anchorEl: HTMLElement) => {
    emit('open-reaction', message, anchorEl)
  }
</script>

<style scoped>
  .message-col {
    min-width: 0;
    position: relative;
  }

  /* 消息头像：可点击弹名片（自己→个人档案，他人→只读名片） */
  .message-avatar {
    cursor: pointer;
    transition: opacity 0.15s;
  }

  .message-avatar:hover {
    opacity: 0.85;
  }

  /* 消息行：默认「头像 + 内容」；自己消息反转为「内容 + 头像」（头像靠右） */
  .message-row--sent {
    flex-direction: row-reverse;
  }

  /* 气泡行：气泡 + 表情添加按钮。按钮 DOM 在气泡前，对方消息靠 row-reverse 换到右侧 */
  .bubble-row {
    display: flex;
    align-items: center;
    gap: 4px;
    width: fit-content;
    max-width: 70%;
  }
  .message-row--sent .bubble-row {
    margin-left: auto;
  }
  .message-row:not(.message-row--sent) .bubble-row {
    flex-direction: row-reverse;
  }

  .message-card {
    /* 气泡内字体统一 15px，子元素（@ 标签等）通过继承生效 */
    font-size: 15px;
    border-radius: 12px;
    max-height: 550px;
    overflow: auto;
    /* 气泡在 .bubble-row 的 flex 行内：按内容收窄、可被压缩，长内容不撑破 70% 上限 */
    flex: 0 1 auto;
    min-width: 0;
  }
  .message-sent {
    /* 自己的气泡：浅主题色底（随主题色联动），文字继承 on-surface 深色 */
    background-color: rgba(var(--v-theme-primary), 0.12);
  }
  .message-received {
    background-color: #f5f5f5;
  }

  /* ===== 黑天模式：硬编码浅色覆盖为暗色，保证黑底上可读 ===== */
  .v-theme--dark .message-sent {
    /* 黑天模式下自己的气泡不再用主题色，与对方气泡一致的暗色底 */
    background-color: rgba(255, 255, 255, 0.08);
  }
  .v-theme--dark .message-received {
    background-color: rgba(255, 255, 255, 0.08);
  }
</style>
