<template>
  <FileDragDropZone @drop-files="composer.addPendingFiles">
    <v-card flat class="d-flex flex-column h-100" :loading="chatMode && isLoadingMessage">
      <!-- chat：ChatHeader 自含分隔线，群功能宿主经 ref 暴露 groupFeature；thread：会话名 + 关注按钮 -->
      <ChatHeader
        v-if="chatMode"
        ref="chatHeaderRef"
        :user="props.user"
        @announcement-updated="handleAnnouncementUpdated"
        @announcement-deleted="markAnnouncementMessagesDeleted"
        @checkin-history="checkinCenterRef?.openHistory()"
      />
      <template v-else>
        <v-card-title class="pa-2 d-flex align-center flex-wrap flex-grow-0 min-w-0">
          <div class="flex-grow-1 min-w-0">
            <div class="thread-panel-name text-left text-truncate">{{ headerTitle }}</div>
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
          <!-- 已关注 → 点击弹出取关确认 -->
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
      </template>

      <!-- 群签到横幅 + 弹窗（仅群聊主会话） -->
      <CheckinCenter
        v-if="chatMode && isGroup && props.user?.uid"
        ref="checkinCenterRef"
        :group-uid="props.user.uid"
      />

      <!-- 消息区：两模式共用 MessageList（feed/paging/messageActions 三组；滚动/分页/置顶根消息
           锚定由组件自持，模式差异已内化在各组的构造值里，壳无需再按 chatMode 逐项换算） -->
      <MessageList
        ref="messageListRef"
        :feed="feed"
        :paging="paging"
        :message-actions="messageActions"
      />

      <!-- 输入区：同一 ChatInputArea，输入态整体走 composer 一组（send/附件动作亦在组内，直接绑事件） -->
      <ChatInputArea
        v-if="!composer.disabled"
        ref="chatInputAreaRef"
        v-model="messageInput"
        v-model:broadcast="broadcastReply"
        :composer="composer"
        :peer="user"
        :is-thread="!chatMode"
        @send="composer.send"
        @file-add="composer.addPendingFiles"
        @start-voice-call="handleStartVoiceCall"
        @start-screen-share="handleStartScreenShare"
        @create-checkin="checkinCenterRef?.openCreate()"
      />
      <div v-else class="thread-recall-disabled">根消息已撤回，无法回复</div>
    </v-card>
    <image-lightbox
      v-model="modals.showLightbox"
      :images="modals.lightboxImages"
      :initial-index="modals.lightboxIndex"
      @edit="modals.openEditorFromLightbox"
    />
    <contact-overview-dialog
      v-model="modals.showForwardDialog"
      mode="forward"
      :exclude-uids="loginUser?.uid ? [loginUser.uid] : []"
      @confirm="modals.handleForwardConfirm"
    ></contact-overview-dialog>
  </FileDragDropZone>
</template>

<script lang="ts" setup>
  import ConfirmPopover from '@/components/ConfirmPopover.vue'
  import ContactOverviewDialog from '@/components/ContactOverviewDialog.vue'
  import ImageLightbox from '@/components/ImageLightbox.vue'
  import { UserEnum } from '@/enums/userEnum'
  import { useLoginUserStore } from '@/stores/loginUserStore'
  import { useScreenShareStore } from '@/stores/screenShareStore'
  import { useVoiceCallStore } from '@/stores/voiceCallStore'
  import FileDragDropZone from '@/views/chat/components/file/FileDragDropZone.vue'
  import CheckinCenter from '@/views/chat/components/group/GroupFeature/CheckinCenter.vue'
  import ChatHeader from '@/views/chat/components/header/ChatHeader.vue'
  import ChatInputArea from '@/views/chat/components/input/ChatInputArea.vue'
  import MessageList from '@/views/chat/components/message/MessageList.vue'
  import { useChatConversation } from '@/views/chat/composables/session/useChatConversation'
  import { useThreadConversation } from '@/views/chat/composables/session/useThreadConversation'
  import type { SessionCtxCommon, SessionPanelProps } from '@/views/chat/types/session'
  import '@styles/common.less'
  import { storeToRefs } from 'pinia'
  import { computed, ref } from 'vue'

  // 会话面板（主聊天面板 × 消息列面板收敛为单组件）：模板/装配在本壳，两种模式的行为
  // 各自打包成会话 composable。mode 按实例静态固定 ⇒ 每实例只实例化其中一个 composable，
  // 各自持有本模式的 feed/草稿/分页状态与 watcher，互不串扰。
  const props = defineProps<SessionPanelProps>()
  const chatMode = computed(() => props.mode === 'chat')
  const isGroup = computed(() => props.user?.type === UserEnum.GROUP)

  // 语音通话 / 屏幕分享（chat 单聊；thread 无 props.user，事件到达即空操作）
  const voiceCallStore = useVoiceCallStore()
  const handleStartVoiceCall = () => {
    if (props.user) voiceCallStore.makeCall(props.user)
  }
  const screenShareStore = useScreenShareStore()
  const handleStartScreenShare = () => {
    if (props.user) screenShareStore.startShare(props.user)
  }
  const loginUserStore = useLoginUserStore()
  const { user: loginUser } = storeToRefs(loginUserStore)

  // DOM ref：输入区 / 消息滚动容器 / 群功能宿主（ChatHeader 内，chat 模式读取 groupFeature）。
  // 类型完备的 SFC 实例 ref 作为结构契约（*Like）传给会话 composable。
  const chatInputAreaRef = ref<InstanceType<typeof ChatInputArea>>()
  const messageListRef = ref<InstanceType<typeof MessageList>>()
  const chatHeaderRef = ref<InstanceType<typeof ChatHeader>>()
  const checkinCenterRef = ref<InstanceType<typeof CheckinCenter>>()

  // 二选一实例化：未激活模式对应的 composable 不创建 ⇒ 不注册其 watcher/WS 订阅/副作用
  const chatCtx =
    props.mode === 'chat'
      ? useChatConversation({
          props,
          chatInputAreaRef,
          messageListRef,
          chatHeaderRef,
          checkinCenterRef,
        })
      : null
  const threadCtx =
    props.mode === 'thread'
      ? useThreadConversation({ props, chatInputAreaRef, messageListRef })
      : null
  const activeCtx: SessionCtxCommon = chatCtx ?? threadCtx!

  // 按子组件关注面收敛到少数几个组对象（feed/paging/messageActions/composer/modals），
  // 模板整体下发给 MessageList/ChatInputArea/弹窗；壳级仅余草稿 v-model 与 loading 状态。
  const {
    feed,
    paging,
    messageActions,
    composer,
    modals,
    isLoadingMessage,
    messageInput,
    broadcastReply,
  } = activeCtx

  // ── chat 专属（模板 v-if=chatMode 分支引用；thread 实例无 chatCtx → 空操作不触达） ──
  const handleAnnouncementUpdated = (oldMessageId: number) =>
    chatCtx?.handleAnnouncementUpdated(oldMessageId)
  const markAnnouncementMessagesDeleted = (announcementId: number) =>
    chatCtx?.markAnnouncementMessagesDeleted(announcementId)

  // ── thread 专属（模板 v-else 分支引用；chat 实例无 threadCtx → 取默认值/空操作） ──
  const headerTitle = computed(() => threadCtx?.headerTitle.value ?? '')
  const followed = computed(() => threadCtx?.followed.value ?? false)
  const followLoading = computed(() => threadCtx?.followLoading.value ?? false)
  const handleFollowToggle = () => threadCtx?.handleFollowToggle()
  const doUnfollow = () => threadCtx?.doUnfollow()
</script>

<style scoped>
  /* 会话名（thread 头部）：与主会话 ChatHeader 的 .chat-header-name 视觉一致（18px/600）。
     消息区的时间分割线/顶部提示等样式由共享 MessageList 自持 */
  .thread-panel-name {
    font-size: 18px;
    font-weight: 600;
    line-height: 1.5;
  }

  .thread-recall-disabled {
    margin: 0 12px 12px;
    padding: 11px 16px;
    border: 1px solid rgba(var(--v-theme-on-surface), 0.12);
    border-radius: 8px;
    background: rgba(var(--v-theme-on-surface), 0.04);
    color: rgba(var(--v-theme-on-surface), 0.58);
    font-size: 13px;
    line-height: 1.4;
    text-align: center;
    user-select: none;
  }
</style>
