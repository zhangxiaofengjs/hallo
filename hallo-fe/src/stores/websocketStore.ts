import { globalToast } from '@/composables/useToast'
import { UserEventTypeEnum } from '@/enums/eventTypeEnum'
import { MessageSegmentType } from '@/enums/messageEnum'
import { ConnectionStatus } from '@/enums/websocketEnum'
import webSocketClient, {
  PUBLIC_TOPICS,
  type PublicTopicEvent,
  type WsEvent,
} from '@/services/webSocketClient'
import { useLoginUserStore } from '@/stores/loginUserStore'
import type { Message, MessageRecallRequest } from '@/types/message'
import type { ShareSignalEvent, ShareSignalRequest } from '@/types/screenShare'
import type { User } from '@/types/user'
import type { VoiceCallEvent, VoiceSignalRequest } from '@/types/voiceCall'
import { clientTimeZone } from '@/utils/dateUtil'
import logService from '@/utils/logUtil'
import notificationUtil from '@/utils/notificationUtil'
import { defineStore } from 'pinia'
import { ref, watch } from 'vue'
import { useSecondaryPanelStore } from './secondaryPanelStore'

// 事件类型
type WsEventType = 'message' | 'event' | 'voiceCall' | 'screenshare' | 'connect'
/** 订阅回调载荷：随通道类型不同（message=消息、event=业务事件、voiceCall/screenshare=信令） */
export type WsPayload = Message | WsEvent | VoiceCallEvent | ShareSignalEvent
type WsSubscriber = (type: WsEventType, data?: WsPayload) => void

// 断线后的重连状态
type ReconnectState = 'idle' | 'reconnecting' | 'failed'

/** 自动重连最大尝试次数：耗尽后提示用户手动点击重连 */
const MAX_RECONNECT_ATTEMPTS = 5
const RECONNECT_INITIAL_DELAY = 2000
const RECONNECT_MAX_DELAY = 10000

/** 第 n 次自动重连的等待间隔，递增并封顶 10 秒 */
const reconnectDelay = (attempt: number) =>
  Math.min(RECONNECT_INITIAL_DELAY * attempt, RECONNECT_MAX_DELAY)

let lifecycleListenersBound = false

export const useWebSocketStore = defineStore('websocket', () => {
  // 状态
  const connectionStatus = ref<ConnectionStatus>(ConnectionStatus.DISCONNECTED)
  // 当前连接用户
  const user = ref<User | null>(null)
  // 当前连接所绑定的空间：WS 连接在握手时锁定空间，换空间必须重连
  const connectedSpaceUid = ref<string | null>(null)
  // 连接错误信息
  const connectionError = ref<string | null>(null)
  // 断线重连状态：reconnecting=自动重连中，failed=自动尝试耗尽
  const reconnectState = ref<ReconnectState>('idle')
  const reconnectAttempts = ref(0)
  // 当前正在浏览的联系人 uid，用于桌面通知判断
  const currentViewingUid = ref<string | null>(null)
  // 订阅者列表
  const subscribers = ref<Set<WsSubscriber>>(new Set())
  // 同一消息可能因多会话重复投递，按稳定标识做幂等处理
  const processedMessageKeys = new Set<string>()

  // ==================== 断线自动重连状态机 ====================
  // 由 webSocketClient 的 connectionClosedHandler 驱动，内置自动重连已关闭
  let reconnectTimer: ReturnType<typeof setTimeout> | null = null
  // 重连代际计数，防止旧尝试的异步结果覆盖新状态
  let reconnectGeneration = 0
  // 服务端停机后暂停自动重连，等待用户手动重连
  let serverShutdown = false

  // 分发事件给订阅者
  const notifySubscribers = (type: WsEventType, data?: WsPayload) => {
    subscribers.value.forEach((subscriber) => {
      try {
        subscriber(type, data)
      } catch (error) {
        logService.error(error, false, `${type} 订阅回调失败`)
      }
    })
  }

  const isDuplicateMessage = (message: Message): boolean => {
    const identity = message.id > 0 ? `${message.to.type}:${message.id}` : message.uid
    const key = `${identity}:${message.status ?? ''}:${message.read ?? ''}`
    if (processedMessageKeys.has(key)) return true
    processedMessageKeys.add(key)
    return false
  }

  // 聊天消息分发函数
  const messageHandler = (message: Message) => {
    logService.log('收到 WebSocket 消息:', message)
    if (isDuplicateMessage(message)) {
      return
    }

    // 是否是自己发送
    const isSelf = message.from.uid === user.value?.uid
    // 标签页可见且窗口有焦点，才算用户正在看
    const isActive = document.visibilityState === 'visible' && document.hasFocus()
    // 群聊比较群 uid，单聊比较发送者 uid
    const chatUid = message.to.type === 'group' ? message.to.uid : message.from.uid
    const isViewingChat = currentViewingUid.value === chatUid
    const isNoticeMessage = message.content?.some((s) => s.type === MessageSegmentType.NOTICE)

    // TODO 消息通知要优化一下 消除这个类的currentViewingUid，现在比较奇怪在这个类里面
    if (!isSelf && !isNoticeMessage) {
      // 消息列回复：仅关注者且不在看该消息列时弹通知
      if (message.threadId != null && !message.broadcast) {
        const panelStore = useSecondaryPanelStore()
        if (message.follow && !panelStore.isWatchingThread(message.to.type, message.threadId)) {
          notificationUtil.show(message.from, message).catch((error) => {
            logService.log('消息列通知失败:', error)
          })
        }
      } else if (!(isActive && isViewingChat)) {
        // 普通消息：标签页不可见、窗口失焦或未浏览对应聊天时弹通知
        notificationUtil.show(message.from, message).catch((error) => {
          logService.log('消息通知失败:', error)
        })
      }
    }

    notifySubscribers('message', message)
  }

  const eventHandler = (event: WsEvent) => {
    logService.log('收到 WebSocket 事件:', event)
    // 语音/屏幕分享等 WS 操作的通用失败提示（聊天页 SEND_FAILED/RECALL_FAILED 仍由各页面处理）
    if (event.eventType === UserEventTypeEnum.WS_ERROR) {
      globalToast.error(typeof event.message === 'string' ? event.message : '操作失败')
    }
    notifySubscribers('event', event)
  }

  const voiceCallHandler = (event: VoiceCallEvent) => {
    logService.log('收到语音通话信令:', event.type, event.callUid)
    notifySubscribers('voiceCall', event)
  }

  const shareHandler = (event: ShareSignalEvent) => {
    logService.log('收到屏幕分享信令:', event.type, event.shareUid)
    notifySubscribers('screenshare', event)
  }

  // 连接建立后通知业务订阅者进行语音/屏幕共享对账
  const connectedHandler = () => {
    if (connectionStatus.value !== ConnectionStatus.CONNECTED) {
      connectionStatus.value = ConnectionStatus.CONNECTED
    }
    logService.log('WebSocket 连接建立，通知对账订阅者')
    notifySubscribers('connect')
  }

  const clearReconnectTimer = () => {
    if (reconnectTimer != null) {
      clearTimeout(reconnectTimer)
      reconnectTimer = null
    }
  }

  const resetReconnect = () => {
    clearReconnectTimer()
    reconnectGeneration++
    reconnectAttempts.value = 0
    reconnectState.value = 'idle'
  }

  const hasConnected = () => connectionStatus.value === ConnectionStatus.CONNECTED

  /** 单次重连尝试：失败则按递增间隔安排下一次，耗尽后置 failed */
  const doReconnectAttempt = async (generation: number) => {
    clearReconnectTimer()
    if (generation !== reconnectGeneration || !user.value || serverShutdown) {
      return
    }

    if (webSocketClient.connected) {
      connectionStatus.value = ConnectionStatus.CONNECTED
      reconnectAttempts.value = 0
      reconnectState.value = 'idle'
      return
    }

    if (connectionStatus.value === ConnectionStatus.CONNECTED) {
      connectionStatus.value = ConnectionStatus.DISCONNECTED
    }

    const attempt = reconnectAttempts.value + 1
    reconnectAttempts.value = attempt
    logService.log(`WebSocket 自动重连（第 ${attempt}/${MAX_RECONNECT_ATTEMPTS} 次）`)

    await connect(user.value, false)
    if (generation !== reconnectGeneration || serverShutdown) {
      return
    }

    if (webSocketClient.connected) {
      connectionStatus.value = ConnectionStatus.CONNECTED
      reconnectAttempts.value = 0
      reconnectState.value = 'idle'
      return
    }

    if (attempt >= MAX_RECONNECT_ATTEMPTS) {
      connectionStatus.value = ConnectionStatus.DISCONNECTED
      reconnectState.value = 'failed'
      return
    }

    reconnectTimer = setTimeout(
      () => {
        void doReconnectAttempt(generation)
      },
      reconnectDelay(attempt + 1)
    )
  }

  /**
   * 开启一轮自动重连，重置尝试次数。
   * 手动点击重连与意外断线都走这里，保证每次重连都有完整的尝试次数。
   */
  const beginReconnectCycle = (immediate = false) => {
    if (!user.value || serverShutdown) {
      return
    }

    clearReconnectTimer()
    const generation = ++reconnectGeneration
    reconnectAttempts.value = 0
    reconnectState.value = 'reconnecting'
    reconnectTimer = setTimeout(
      () => {
        void doReconnectAttempt(generation)
      },
      immediate ? 0 : reconnectDelay(1)
    )
  }

  /** 连接意外断开（连接已建立后被断开）时由 webSocketClient 回调 */
  const handleSocketClosed = () => {
    // 仅处理已连接后的断开，连接中/未连接失败由 connect() 自己收尾
    if (!user.value || serverShutdown || !hasConnected()) {
      return
    }
    connectionStatus.value = ConnectionStatus.DISCONNECTED
    logService.log('与服务器断开连接，开始自动重连')
    beginReconnectCycle()
  }

  /** 页面恢复、网络恢复或标签页重新可见时检查连接 */
  const recoverAfterResume = () => {
    if (!user.value || serverShutdown || connectionStatus.value === ConnectionStatus.CONNECTING) {
      return
    }

    if (webSocketClient.connected) {
      if (connectionStatus.value !== ConnectionStatus.CONNECTED) {
        connectionStatus.value = ConnectionStatus.CONNECTED
        notifySubscribers('connect')
      }
      return
    }

    connectionStatus.value = ConnectionStatus.DISCONNECTED
    beginReconnectCycle(true)
  }

  /** 收到服务器停机通知后停止自动重连，直接提示用户手动重连 */
  const handleServerShutdown = () => {
    clearReconnectTimer()
    reconnectGeneration++
    reconnectAttempts.value = 0
    reconnectState.value = 'failed'
    serverShutdown = true
    try {
      webSocketClient.disconnect()
    } catch (error) {
      logService.error(error, false, '服务器停机断开 WebSocket 失败')
    }
    connectionStatus.value = ConnectionStatus.DISCONNECTED
    logService.log('服务器停机通知，等待手动重连')
  }

  /** 公共广播处理：服务器停机则断开并等待手动重连 */
  const topicHandler = (event: PublicTopicEvent) => {
    if (event.topic !== PUBLIC_TOPICS.SYSTEM_SHUTDOWN) {
      return
    }
    logService.log('收到服务器停机通知:', event.data)
    handleServerShutdown()
  }

  // 手动点击重连：开启全新一轮自动尝试
  const reconnect = () => {
    logService.log('手动重连 WebSocket')
    serverShutdown = false
    beginReconnectCycle(true)
  }

  // 页面恢复、网络恢复和标签页重新可见时主动检查连接
  if (!lifecycleListenersBound) {
    lifecycleListenersBound = true
    window.addEventListener('online', recoverAfterResume)
    window.addEventListener('pageshow', recoverAfterResume)
    document.addEventListener('visibilitychange', () => {
      if (document.visibilityState === 'visible') {
        recoverAfterResume()
      }
    })
  }

  // ==================== 订阅 ====================
  const subscribe = (callback: WsSubscriber) => {
    subscribers.value.add(callback)
    return () => {
      subscribers.value.delete(callback)
    }
  }

  const connect = async (u: User, scheduleRetry = true): Promise<boolean> => {
    const loginUserStore = useLoginUserStore()
    // 建连/断线自发重连一律读「当前」activeSpaceUid（不缓存旧值）：
    // 切空间由后端 HTTP 端点翻转会话、不重连；连接若随后断开，自发重连会带着
    // 已更新的 activeSpaceUid 重新握手，从而落到正确空间
    const spaceUid = loginUserStore.activeSpaceUid
    if (!spaceUid) {
      const error = new Error('尚未选择空间，无法建立 WebSocket 连接')
      logService.error(error, true, 'WebSocket 连接失败')
      connectionError.value = error.message
      connectionStatus.value = ConnectionStatus.DISCONNECTED
      if (scheduleRetry && !serverShutdown) {
        beginReconnectCycle()
      } else {
        reconnectState.value = 'failed'
      }
      return false
    }

    if (
      connectionStatus.value === ConnectionStatus.CONNECTED &&
      user.value?.uid === u.uid &&
      connectedSpaceUid.value === spaceUid &&
      webSocketClient.connected
    ) {
      logService.log('WebSocket 已连接，跳过重复初始化')
      return true
    }

    // 已有连接尝试在途，跳过，避免并发创建多个 client
    if (connectionStatus.value === ConnectionStatus.CONNECTING) {
      logService.log('WebSocket 连接中，跳过重复初始化')
      return false
    }

    if (user.value?.uid !== u.uid) {
      serverShutdown = false
      processedMessageKeys.clear()
    }

    try {
      connectionStatus.value = ConnectionStatus.CONNECTING
      connectionError.value = null
      user.value = u
      logService.log('初始化 WebSocket 连接:' + u.uid)

      await webSocketClient.init(u.uid, loginUserStore.loginToken || '', spaceUid, {
        connectedHandler,
        messageHandler,
        eventHandler,
        voiceCallHandler,
        shareHandler,
        topicHandler,
        connectionClosedHandler: handleSocketClosed,
      })

      if (!webSocketClient.connected) {
        throw new Error('WebSocket 连接已断开')
      }

      connectionStatus.value = ConnectionStatus.CONNECTED
      connectedSpaceUid.value = spaceUid
      reconnectAttempts.value = 0
      reconnectState.value = 'idle'
      logService.log('WebSocket 连接成功')
      return true
    } catch (error) {
      const attempt = reconnectAttempts.value
      const attemptText = attempt > 0 ? `（已尝试 ${attempt}/${MAX_RECONNECT_ATTEMPTS} 次）` : ''
      logService.error(error, true, `WebSocket 连接失败${attemptText}`)
      connectionError.value = error instanceof Error ? error.message : '连接失败'
      connectionStatus.value = ConnectionStatus.DISCONNECTED
      if (scheduleRetry && !serverShutdown) {
        beginReconnectCycle()
      } else {
        reconnectState.value = 'failed'
      }
      return false
    } finally {
      logService.log('WebSocket 连接状态:', connectionStatus.value)
    }
  }

  // 断开连接（登出 / 应用卸载）
  const disconnect = () => {
    logService.log('断开 WebSocket 连接')
    resetReconnect()
    serverShutdown = false
    try {
      webSocketClient.disconnect()
    } catch (error) {
      logService.error(error, false, '断开 WebSocket 连接失败')
    } finally {
      connectionStatus.value = ConnectionStatus.DISCONNECTED
      user.value = null
      connectionError.value = null
      connectedSpaceUid.value = null
      processedMessageKeys.clear()
    }
  }

  // 发送消息
  const sendMessage = (message: Message) => {
    if (connectionStatus.value !== ConnectionStatus.CONNECTED) {
      throw new Error('WebSocket 未连接')
    }
    const sent = webSocketClient.send(
      '/server/send-message',
      {
        uid: message.uid,
        from: {
          id: message.from.id,
          uid: message.from.uid,
          type: message.from.type,
        },
        to: { id: message.to.id, uid: message.to.uid, type: message.to.type },
        content: message.content,
        // 消息列回复：threadId 指向根消息；broadcast 决定推送范围
        threadId: message.threadId,
        broadcast: message.broadcast,
      },
      // 客户端时区：机器人提示里的「现在是」按它算，任务时刻也按它解释
      { timeZone: clientTimeZone() }
    )
    if (!sent) {
      throw new Error('WebSocket 连接不可用')
    }
    return sent
  }

  // 发送已读回执
  const sendReadReceipt = (
    fromUid: string,
    toUid: string,
    targetType: string,
    lastReadMessageId?: number
  ) => {
    if (connectionStatus.value === ConnectionStatus.CONNECTED) {
      webSocketClient.send('/server/chat.read', {
        type: 'READ',
        fromId: fromUid,
        toId: toUid,
        targetType,
        lastReadMessageId,
      })
    }
  }

  // 撤回消息
  const sendRecallRequest = (request: MessageRecallRequest) => {
    if (connectionStatus.value !== ConnectionStatus.CONNECTED) {
      throw new Error('WebSocket 未连接')
    }
    const sent = webSocketClient.send('/server/chat.recall', request)
    if (!sent) {
      throw new Error('WebSocket 连接不可用')
    }
    return sent
  }

  const sendVoiceCall = (
    type: 'offer' | 'answer' | 'reject' | 'hangup',
    payload: VoiceSignalRequest
  ) => {
    if (connectionStatus.value === ConnectionStatus.CONNECTED) {
      webSocketClient.send(`/server/voice.${type}`, payload)
    }
  }

  const sendShare = (
    type: 'offer' | 'answer' | 'reject' | 'hangup',
    payload: ShareSignalRequest
  ) => {
    if (connectionStatus.value === ConnectionStatus.CONNECTED) {
      webSocketClient.send(`/server/share.${type}`, payload)
    }
  }

  // 设置当前正在浏览的联系人
  const setCurrentViewingUid = (uid: string | null) => {
    currentViewingUid.value = uid
  }

  // 「正在浏览的会话」是空间维度状态：切空间后旧会话 uid 在新空间无意义，
  // 置空避免切空间与路由跳转之间的窗口期误判 isViewingChat
  watch(
    () => useLoginUserStore().activeSpaceUid,
    (spaceUid, previous) => {
      if (previous && spaceUid !== previous) {
        currentViewingUid.value = null
        processedMessageKeys.clear()
      }
    }
  )

  return {
    user,
    connectedSpaceUid,
    connectionError,
    connectionStatus,
    reconnectState,
    reconnectAttempts,
    currentViewingUid,
    connect,
    reconnect,
    clientSessionId: () => webSocketClient.clientSessionId,
    disconnect,
    setCurrentViewingUid,
    subscribe,
    sendMessage,
    sendReadReceipt,
    sendRecallRequest,
    sendVoiceCall,
    sendShare,
  }
})
