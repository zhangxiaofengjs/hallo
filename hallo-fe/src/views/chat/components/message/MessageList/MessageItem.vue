<template>
  <!-- 单根 div：父级 v-list-item 包裹（根消息/回复/通知分支差异留在面板侧） -->
  <div>
    <!-- 已撤回的消息 -->
    <div v-if="message.status === MessageStatus.RECALLED" class="d-flex flex-column align-center">
      <MessageRecalledCard :message="message" @re-edit="(m) => emit('re-edit', m)" />
      <MessageThreadInfoBar
        v-if="showThreadInfo && (message.replyCount ?? 0) > 0"
        :message="message"
      />
    </div>
    <!-- 自己发送的消息（右对齐） -->
    <div
      v-else-if="message.from.uid === loginUser?.uid"
      class="d-flex align-start justify-end message-row"
      @mouseenter="isHovered = true"
      @mouseleave="isHovered = false"
    >
      <div class="d-flex flex-column align-end flex-grow-1 message-col">
        <MessageTimeRow :message="message" />
        <div class="bubble-row bubble-row--sent">
          <!-- 表情添加按钮（自己消息在气泡左侧）：鼠标悬停即打开表情选择器（点击保留兼容触屏） -->
          <MessageReactionAddBtn :show="isHovered" @mouseenter="openReactionPicker" />
          <!-- 消息气泡：公告/签到可点击，普通走右键菜单（内容在内部按段类型分支） -->
          <v-card
            flat
            class="message-card message-sent h-scrollbar"
            :class="announcementSegment ? announcementCardClass(message) : ''"
            :ripple="false"
            @contextmenu.prevent="onBubbleContextmenu"
          >
            <v-card-text class="pt-2 pl-3 pr-3 pb-2">
              <GroupAnnouncementMessageCard
                v-if="announcementSegment"
                :key="`ann-${message.uid || message.id}-${announcementSegment?.deleted ?? 0}`"
                :message="message"
                @announcement-click="handleAnnouncementClick"
              />
              <CheckinMessageCard
                v-else-if="checkinSegment"
                :message="message"
                @checkin-detail="(checkinId: number) => emit('checkin-detail', checkinId)"
              />
              <MessageSegmentRenderer
                v-else
                :segments="message.content ?? []"
                :member-name-map="memberNameMap"
                @lightbox="(imageKey: string) => emit('lightbox', message, imageKey)"
                @image-loaded="() => emit('image-loaded')"
                @checkin-detail="(checkinId: number) => emit('checkin-detail', checkinId)"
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
        </div>
        <!-- 签到计数行（卡片下方，与消息列回复行同款，点击 → 详情） -->
        <div
          v-if="showThreadInfo && checkinSegment"
          class="checkin-count-row"
          @click="openCheckinDetail"
        >
          <div v-if="checkinAvatars !== null" class="checkin-count-avatars">
            <v-avatar
              v-if="checkinAvatars.length === 0"
              icon="mdi-account-outline"
              size="20"
              class="checkin-count-avatar checkin-count-avatar--empty"
            />
            <v-avatar
              v-for="(u, i) in checkinAvatars"
              :key="u.uid"
              :color="toolService.getAvatarColor(u.uid)"
              :text="u.nickname?.substring(0, 1) || ''"
              :image="resolveAvatarUrl(u.avatar)"
              size="20"
              class="checkin-count-avatar"
              :style="{ marginLeft: i > 0 ? '-8px' : '0' }"
            />
          </div>
          <span class="checkin-count-text">
            {{ checkinSegment.completedCount ?? 0 }}/{{ checkinSegment.totalCount ?? 0 }} 已签到
          </span>
        </div>
        <!-- 底部信息行：thread 回复信息 + 点赞徽标同行显示（thread 在前），自右对齐 -->
        <div v-if="hasMetaInfo" class="meta-row">
          <MessageThreadInfoBar
            v-if="showThreadInfo && (message.replyCount ?? 0) > 0"
            :message="message"
          />
          <MessageReactionBar
            :message="message"
            @toggle-reaction="(m, r) => emit('toggle-reaction', m, r)"
          />
        </div>
      </div>
      <div class="pl-2">
        <Avatar
          :text="message.from.nickname"
          :avatar="loginUser?.avatar"
          size="33"
          class="text-h6 message-avatar"
          @click="userCardStore.open(message.from)"
        />
      </div>
    </div>
    <!-- 对方发送的消息（左对齐） -->
    <div
      v-else
      class="d-flex align-start message-row"
      @mouseenter="isHovered = true"
      @mouseleave="isHovered = false"
    >
      <div class="pr-2">
        <Avatar
          :text="message.from.nickname"
          :avatar="message.from.avatar"
          size="33"
          class="text-h6 message-avatar"
          @click="userCardStore.open(message.from, props.isGroup ? 'group' : 'dm')"
        />
      </div>
      <div class="d-flex flex-column align-start flex-grow-1 message-col">
        <!-- 顶部信息行：显示发送者昵称和时间 -->
        <MessageTimeRow :message="message" />
        <div class="bubble-row">
          <!-- 消息气泡：公告/签到可点击，普通走右键菜单（内容在内部按段类型分支） -->
          <v-card
            flat
            class="message-card message-received h-scrollbar"
            :class="announcementSegment ? announcementCardClass(message) : ''"
            :ripple="false"
            @contextmenu.prevent="onBubbleContextmenu"
          >
            <v-card-text class="pt-2 pl-3 pr-3 pb-2">
              <GroupAnnouncementMessageCard
                v-if="announcementSegment"
                :key="`ann-${message.uid || message.id}-${announcementSegment?.deleted ?? 0}`"
                :message="message"
                @announcement-click="handleAnnouncementClick"
              />
              <CheckinMessageCard
                v-else-if="checkinSegment"
                :message="message"
                @checkin-detail="(checkinId: number) => emit('checkin-detail', checkinId)"
              />
              <MessageSegmentRenderer
                v-else
                :segments="message.content ?? []"
                :member-name-map="memberNameMap"
                :thinking="isStreamingBubble"
                @lightbox="(imageKey: string) => emit('lightbox', message, imageKey)"
                @image-loaded="() => emit('image-loaded')"
                @checkin-detail="(checkinId: number) => emit('checkin-detail', checkinId)"
              />
            </v-card-text>
          </v-card>
          <!-- 表情添加按钮（对方消息在气泡右侧）：鼠标悬停即打开表情选择器（点击保留兼容触屏） -->
          <MessageReactionAddBtn :show="isHovered" @mouseenter="openReactionPicker" />
        </div>
        <!-- 签到计数行（卡片下方，与消息列回复行同款，点击 → 详情） -->
        <div
          v-if="showThreadInfo && checkinSegment"
          class="checkin-count-row"
          @click="openCheckinDetail"
        >
          <div v-if="checkinAvatars !== null" class="checkin-count-avatars">
            <v-avatar
              v-if="checkinAvatars.length === 0"
              icon="mdi-account-outline"
              size="20"
              class="checkin-count-avatar checkin-count-avatar--empty"
            />
            <v-avatar
              v-for="(u, i) in checkinAvatars"
              :key="u.uid"
              :color="toolService.getAvatarColor(u.uid)"
              :text="u.nickname?.substring(0, 1) || ''"
              :image="resolveAvatarUrl(u.avatar)"
              size="20"
              class="checkin-count-avatar"
              :style="{ marginLeft: i > 0 ? '-8px' : '0' }"
            />
          </div>
          <span class="checkin-count-text">
            {{ checkinSegment.completedCount ?? 0 }}/{{ checkinSegment.totalCount ?? 0 }} 已签到
          </span>
        </div>
        <!-- 底部信息行：thread 回复信息 + 点赞徽标同行显示（thread 在前），自左对齐 -->
        <div v-if="hasMetaInfo" class="meta-row">
          <MessageThreadInfoBar
            v-if="showThreadInfo && (message.replyCount ?? 0) > 0"
            :message="message"
          />
          <MessageReactionBar
            :message="message"
            @toggle-reaction="(m, r) => emit('toggle-reaction', m, r)"
          />
        </div>
      </div>
    </div>
  </div>
</template>

<script lang="ts" setup>
  import Avatar from '@/components/Avatar.vue'
  import { MessageStatus, SendStatus } from '@/enums/messageEnum'
  import { useLoginUserStore } from '@/stores/loginUserStore'
  import { useUserCardStore } from '@/stores/userCardStore'
  import type { Message } from '@/types/message'
  import { announcementCardClass, getAnnouncementSystemSegment } from '@/utils/announcementUtil'
  import { resolveAvatarUrl } from '@/utils/avatarUtil'
  import { getCheckinSegment } from '@/utils/checkinUtil'
  import toolService from '@/utils/toolUtil'
  import CheckinMessageCard from '@/views/chat/components/group/GroupFeature/CheckinCenter/CheckinMessageCard.vue'
  import GroupAnnouncementMessageCard from '@/views/chat/components/message/MessageList/MessageItem/AnnouncementMessageCard.vue'
  import MessageReactionAddBtn from '@/views/chat/components/message/MessageList/MessageItem/MessageReactionAddBtn.vue'
  import MessageReactionBar from '@/views/chat/components/message/MessageList/MessageItem/MessageReactionBar.vue'
  import MessageRecalledCard from '@/views/chat/components/message/MessageList/MessageItem/MessageRecalledCard.vue'
  import MessageSegmentRenderer from '@/views/chat/components/message/MessageList/MessageItem/MessageSegmentRenderer.vue'
  import MessageThreadInfoBar from '@/views/chat/components/message/MessageList/MessageItem/MessageThreadInfoBar.vue'
  import MessageTimeRow from '@/views/chat/components/message/MessageList/MessageItem/MessageTimeRow.vue'
  import { storeToRefs } from 'pinia'
  import { computed, ref } from 'vue'

  const props = withDefaults(
    defineProps<{
      message: Message
      /** 是否群聊（决定对方消息是否显示昵称行） */
      isGroup: boolean
      /** 群成员 uid → 昵称 映射（渲染 @ 时把历史消息的 uid 解析回昵称） */
      memberNameMap?: Record<string, string>
      /** 是否显示回复数行（thread 面板传 false，不渲染） */
      showThreadInfo?: boolean
    }>(),
    {
      memberNameMap: () => ({}),
      showThreadInfo: true,
    }
  )

  const emit = defineEmits<{
    're-edit': [message: Message]
    /** imageKey 用于灯箱定位：IMAGE 段传 fileUid、markdown 内嵌图传 <img> src；message 兜底定位 */
    lightbox: [message: Message, imageKey: string]
    'announcement-click': [announcementId: number]
    /** 点击签到卡片标题/详情 → 打开签到详情 */
    'checkin-detail': [checkinId: number]
    'image-loaded': []
    /** 切换表情反应（已点→取消，未点→添加） */
    'toggle-reaction': [message: Message, reaction: string]
    /** 表情添加按钮被点击：把消息 + 按钮元素交给 MessageList 上的共享表情选择器定位打开 */
    'open-reaction-picker': [message: Message, anchorEl: HTMLElement]
    /** 气泡右键：把消息交给 MessageList 上的共享右键菜单定位打开（内部自行判断可操作性） */
    'open-context-menu': [message: Message, event: MouseEvent]
  }>()

  const loginUserStore = useLoginUserStore()
  const { user: loginUser } = storeToRefs(loginUserStore)
  const userCardStore = useUserCardStore()

  // 公告消息片段（决定气泡是否走可点击的公告样式）
  const announcementSegment = computed(() => getAnnouncementSystemSegment(props.message))

  // AI 流式思考态气泡（uid 以 stream- 前缀标识）：内容末尾显示三点动画
  const isStreamingBubble = computed(() => (props.message.uid ?? '').startsWith('stream-'))

  // 鼠标悬停消息时显示气泡侧边表情添加按钮（默认隐藏，避免常驻图标杂乱）
  const isHovered = ref(false)

  // 底部信息行是否渲染：有回复数（未隐藏）或有任一表情反应，避免空行占位
  const hasMetaInfo = computed(
    () =>
      (props.showThreadInfo && (props.message.replyCount ?? 0) > 0) ||
      (props.message.reactions ?? []).length > 0
  )

  // 表情添加按钮点击 → 交给共享的表情选择器（MessageList 单实例）以按钮为锚点打开
  const openReactionPicker = (event: MouseEvent) => {
    emit('open-reaction-picker', props.message, event.currentTarget as HTMLElement)
  }

  // 签到消息片段（走宽版签到卡片分支）
  const checkinSegment = computed(() => getCheckinSegment(props.message))

  /** 卡片下方签到计数行点击 → 打开签到详情 */
  const openCheckinDetail = () => {
    const id = checkinSegment.value?.checkinId
    if (id) emit('checkin-detail', id)
  }

  /** 计数行头像：有已签成员 → 真实头像（前 3）；0 人 → 空数组（渲染占位头像，保持行布局稳定）；
   * 计数 > 0 但详情未拉取 → null（暂不显示头像区） */
  const checkinAvatars = computed(() => {
    const seg = checkinSegment.value
    if (!seg) return null
    const signed = seg.signedUsers ?? []
    if (signed.length > 0) return signed.slice(0, 3)
    if ((seg.completedCount ?? 0) === 0) return []
    return null
  })

  /** 点击公告卡片（guard 在 AnnouncementMessageCard 内完成）→ 转发给 MessageList 打开详情 */
  const handleAnnouncementClick = (announcementId: number) => {
    emit('announcement-click', announcementId)
  }

  /** 气泡 @contextmenu：公告/签到气泡不弹右键菜单；普通消息交给 MessageList 上的共享右键菜单 */
  const onBubbleContextmenu = (event: MouseEvent) => {
    if (announcementSegment.value || checkinSegment.value) return
    openContextMenu(event)
  }

  /** 气泡 @contextmenu → 交给 MessageList 上的共享右键菜单（内部自行判断可操作性并定位打开） */
  const openContextMenu = (event: MouseEvent) => {
    emit('open-context-menu', props.message, event)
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

  /* 气泡行：气泡 + 表情添加按钮（自己消息按钮在左，对方消息按钮在右） */
  .bubble-row {
    display: flex;
    align-items: center;
    gap: 4px;
    width: fit-content;
    max-width: 70%;
  }
  .bubble-row--sent {
    margin-left: auto;
  }

  /* 底部信息行：thread 回复信息 + 点赞徽标同行显示（thread 在前），
     跟随 message-col 的左右对齐；间距由 child 自带 margin-top 提供 */
  .meta-row {
    display: flex;
    flex-wrap: wrap;
    align-items: center;
    gap: 6px;
  }

  .message-card {
    /* 气泡内字体统一 15px，子元素（@ 标签等）通过继承生效 */
    font-size: 15px;
    border-radius: 12px;
    max-height: 550px;
    overflow: auto;
  }
  .message-sent {
    /* 自己的气泡：浅主题色底（随主题色联动），文字继承 on-surface 深色 */
    background-color: rgba(var(--v-theme-primary), 0.12);
    flex: 0 1 auto;
    min-width: 0;
  }
  .message-received {
    background-color: #f5f5f5;
    flex: 0 1 auto;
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

  /* 公告消息气泡：可点击查看详情（宽度与普通气泡一致 70%） */
  .message-card.announcement-bubble {
    cursor: pointer;
  }

  /* 签到计数行：卡片下方，与消息列回复行同款（点击 → 详情） */
  .checkin-count-row {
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

  .checkin-count-row:hover {
    background: rgba(var(--v-theme-on-surface), 0.06);
    color: rgb(var(--v-theme-primary));
  }

  .checkin-count-avatars {
    display: flex;
    align-items: center;
    padding-left: 8px;
  }

  .checkin-count-avatar {
    border: 1px solid rgb(var(--v-theme-surface));
  }

  /* 0 人占位头像：中性灰，弱于真实头像 */
  .checkin-count-avatar--empty {
    background: rgba(var(--v-theme-on-surface), 0.08);
    color: rgba(var(--v-theme-on-surface), 0.4);
  }

  .checkin-count-text {
    white-space: nowrap;
  }


  .announcement-bubble--deleted {
    opacity: 0.55;
    cursor: default !important;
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
