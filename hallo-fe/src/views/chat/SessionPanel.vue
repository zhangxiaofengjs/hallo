<template>
  <FileDragDropZone @drop-files="chatInputComposer.addPendingFiles">
    <v-card flat class="d-flex flex-column h-100">
      <!-- 头部标题区域 -->
      <ChatHeader :mode="mode" :user="props.user" :members="members" :actions="headerActions" />
      <!-- 横幅区域 -->
      <component :is="action.component" v-for="action in bannerActions" :key="action.id" />
      <!-- 消息区 -->
      <MessageList ref="messageListRef" :loader="messageLoader" />
      <!-- 输入区（根消息撤回时的只读提示由输入区自行处理） -->
      <ChatInputView
        ref="chatInputAreaRef"
        :composer="chatInputComposer"
        :input-actions="inputActions"
        :mention-users="members"
      />
    </v-card>
  </FileDragDropZone>
</template>

<script lang="ts" setup>
  import type { WsEvent } from '@/services/webSocketClient'
  import type { PanelTab } from '@/stores/secondaryPanelStore'
  import { useWebSocketStore } from '@/stores/websocketStore'
  import type { User } from '@/types/user'
  import FileDragDropZone from '@/views/chat/components/file/FileDragDropZone.vue'
  import ChatHeader from '@/views/chat/components/header/ChatHeader.vue'
  import ChatInputView from '@/views/chat/components/input/ChatInputView.vue'
  import MessageList from '@/views/chat/components/message/MessageList.vue'
  import { useSession } from '@/views/chat/composables/session/useSession'
  import { conversationFeatures } from '@/views/chat/features/index'
  import {
    type BannerAction,
    type HeaderAction,
    type HeaderActionItem,
    type InputAction,
    type MenuAction,
    type MenuActionItem,
  } from '@/views/chat/features/types'
  import type { SessionMode } from '@/views/chat/types/session'
  import '@styles/common.less'
  import { computed, onMounted, onUnmounted, ref, toRef, watch } from 'vue'

  const props = defineProps<{
    /** main | thread：二选一，决定面板形态 */
    mode: SessionMode
    /** main：当前会话对象（初始/路由跳转期间可为空） */
    user?: User
    /** main：要定位的消息 id（判重/清理由面板在定位成功后完成） */
    targetMessageId?: number | null
    /** thread：消息列 Tab（实例与 Tab 一一对应，SecondaryPanelView 按 key 复用） */
    tab?: PanelTab
  }>()

  // DOM ref：输入区 / 消息滚动容器。类型完备的 SFC 实例 ref 作为结构契约（*Like）传给会话 composable。
  const chatInputRef = ref<InstanceType<typeof ChatInputView>>()
  const messageListRef = ref<InstanceType<typeof MessageList>>()

  // 会话面板（主聊天面板 × 消息列面板收敛为单组件）：模板/装配在本壳，模式差异由
  // useSession 按 mode 选行为实现（未选中的模式不建 watcher/WS 订阅），
  // 共享状态只建一份，互不串扰。
  const session = useSession({
    mode: props.mode,
    user: toRef(props, 'user'),
    targetMessageId: toRef(props, 'targetMessageId'),
    tab: toRef(props, 'tab'),
    chatInputRef,
    messageListRef,
  })

  // 按子组件关注面收敛：消息流下发 loader，输入区下发 composer，头部下发成员列表；
  // 模式专属展示（标题、根消息撤回提示）由对应组件通过 thread 上下文自行获取。
  const { sessionContext, messageLoader, chatInputComposer, members } = session

  const enabledFeatures = computed(() =>
    conversationFeatures
      .filter((feature) => feature.when?.(sessionContext) ?? true)
      .sort((a, b) => (a.order ?? 0) - (b.order ?? 0))
  )

  // 领域 WS 事件：群信息变更已由名录统一处理；这里只把事件分发给已启用的特性
  const websocketStore = useWebSocketStore()
  let unsubscribeFeatureEvents: (() => void) | null = null

  /** 让特性清理树外资源（命令式弹窗等）：会话切换或面板卸载时调用 */
  const disposeFeatures = (reason: 'switch' | 'unmount') => {
    for (const feature of conversationFeatures) feature.onDispose?.(reason)
  }

  // 同一面板内切换群/联系人：旧会话的树外弹窗一律关闭
  watch(
    () => [props.mode, props.user?.uid, props.user?.type],
    () => {
      if (props.mode === 'main') disposeFeatures('switch')
    }
  )

  onMounted(() => {
    unsubscribeFeatureEvents = websocketStore.subscribe((type, data) => {
      if (type !== 'event' || !data) return
      for (const feature of enabledFeatures.value) {
        feature.onEvent?.(data as WsEvent, sessionContext)
      }
    })
  })
  onUnmounted(() => {
    if (unsubscribeFeatureEvents) {
      unsubscribeFeatureEvents()
      unsubscribeFeatureEvents = null
    }
    // 清理本面板启用过的特性资源；消息列面板不持有主会话的弹窗
    for (const feature of enabledFeatures.value) feature.onDispose?.('unmount')
  })

  // 特性动作：一次求值，再按落点分发
  const featureActions = computed(() =>
    enabledFeatures.value.flatMap((feature) => feature.actions?.(sessionContext) ?? [])
  )

  // 横幅：按 order 追加到消息列表上方（visibleWhen 只控制是否挂载）
  const bannerActions = computed<BannerAction[]>(() =>
    featureActions.value
      .filter((action): action is BannerAction => action.placement === 'banner')
      .filter((action) => action.visibleWhen?.(sessionContext) ?? true)
      .sort((a, b) => (a.order ?? 0) - (b.order ?? 0))
  )

  // 头部动作：header 组件 + ⋮ 菜单；菜单的 run 在此绑定上下文
  const toHeaderActionItem = (
    action: HeaderAction | MenuAction
  ): HeaderActionItem | MenuActionItem => {
    if (action.placement === 'header') {
      return { id: action.id, placement: 'header', component: action.component }
    }
    const run = action.run
    return {
      id: action.id,
      placement: 'menu',
      icon: action.icon,
      title: action.title,
      run: () => {
        // 动作可能是异步的：统一兜住 rejection，避免未处理的 Promise
        Promise.resolve(run(sessionContext)).catch((error) => {
          console.error('会话特性动作失败', error)
        })
      },
    }
  }

  const headerActions = computed<(HeaderActionItem | MenuActionItem)[]>(() =>
    featureActions.value
      .filter(
        (action): action is HeaderAction | MenuAction =>
          action.placement === 'header' || action.placement === 'menu'
      )
      .sort((a, b) => (a.order ?? 0) - (b.order ?? 0))
      .map(toHeaderActionItem)
  )

  // 输入区只消费 input 动作（按 order 排序）
  const inputActions = computed<InputAction[]>(() =>
    featureActions.value
      .filter((action): action is InputAction => action.placement === 'input')
      .sort((a, b) => (a.order ?? 0) - (b.order ?? 0))
  )
</script>
