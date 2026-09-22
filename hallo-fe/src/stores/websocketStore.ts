import { useToast } from '@/composables/useToast'
import { UserEventTypeEnum } from '@/enums/eventTypeEnum'
import { MessageSegmentType } from '@/enums/messageEnum'
import { ConnectionStatus } from '@/enums/websocketEnum'
import webSocketClient from '@/services/webSocketClient'
import { useLoginUserStore } from '@/stores/loginUserStore'
import type { Message, MessageRecallRequest } from '@/types/message'
import type { ShareSignalEvent, ShareSignalRequest } from '@/types/screenShare'
import type { User } from '@/types/user'
import type { VoiceCallEvent, VoiceSignalRequest } from '@/types/voiceCall'
import logService from '@/utils/logUtil'
import notificationUtil from '@/utils/notificationUtil'
import { defineStore } from 'pinia'
import { ref } from 'vue'
import { useSecondaryPanelStore } from './secondaryPanelStore'

// 事件类型
type WsEventType = 'message' | 'event' | 'voiceCall' | 'screenshare' | 'connect'
type WsSubscriber = (type: WsEventType, data?: any) => void

export const useWebSocketStore = defineStore('websocket', () => {
  // 状态
  const connectionStatus = ref<ConnectionStatus>(ConnectionStatus.DISCONNECTED)
  // 当前连接用户
  const user = ref<User | null>(null)
  // 连接错误信息
  const connectionError = ref<string | null>(null)

  // 当前正在浏览的联系人 uid（用于桌面通知判断）
  const currentViewingUid = ref<string | null>(null)

  // 订阅者列表
  const subscribers = ref<Set<WsSubscriber>>(new Set())

  // 分发
  const notifySubscribers = (type: WsEventType, data?: any) => {
    subscribers.value.forEach((subscriber) => {
      try {
        subscriber(type, data)
      } catch (error: any) {
        logService.error(error, false, `${type} 订阅者处理失败`)
      }
    })
  }

  // 聊天消息分发函数
  const messageHandler = (message: Message) => {
    logService.log('收到 WebSocket 消息:', message)

    // 是否是自己发送
    const isSelf = message.from.uid === user.value?.uid
    // 标签页可见 且 浏览器窗口有焦点 才算用户正在看
    const isActive = document.visibilityState === 'visible' && document.hasFocus()
    // 群聊时比较的是群 uid，单聊时比较的是发送者 uid
    const chatUid = message.to.type === 'group' ? message.to.uid : message.from.uid
    const isViewingChat = currentViewingUid.value === chatUid
    const isNoticeMessage = message.content?.some((s) => s.type === MessageSegmentType.NOTICE)

    if (!isSelf && !isNoticeMessage) {
      // 消息列回复（非广播）：仅关注者（后端按人标记 follow）且不在看该消息列时弹；
      // 未关注一律不弹（回复数/红点同步不依赖通知）
      if (message.threadId != null && !message.broadcast) {
        const panelStore = useSecondaryPanelStore()
        if (message.follow && !panelStore.isWatchingThread(message.to.type, message.threadId)) {
          notificationUtil.show(message.from, message).catch((e) => {
            logService.log('桌面通知弹出失败:', e)
          })
        }
      } else if (!(isActive && isViewingChat)) {
        // 普通消息：非自己发送 且（标签页不可见 / 窗口失焦 / 未在浏览对应聊天）时弹出
        notificationUtil.show(message.from, message).catch((e) => {
          logService.log('桌面通知弹出失败:', e)
        })
      }
    }

    notifySubscribers('message', message)
  }

  const eventHandler = (event: any) => {
    logService.log('收到 WebSocket 事件:', event)
    // 语音/屏幕分享等 WS 操作的通用失败提示（聊天页 SEND_FAILED/RECALL_FAILED 仍由各页面处理）
    if (event?.eventType === UserEventTypeEnum.WS_ERROR) {
      useToast().error(event.message || '操作失败')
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

  const connectedHandler = () => {
    logService.log('WebSocket 连接建立，通知对账订阅者')
    notifySubscribers('connect')
  }

  // 订阅
  const subscribe = (callback: WsSubscriber) => {
    subscribers.value.add(callback)
    return () => {
      subscribers.value.delete(callback)
    }
  }

  const connect = async (u: User) => {
    if (connectionStatus.value === ConnectionStatus.CONNECTED && user.value?.uid === u.uid) {
      logService.log('WebSocket 已连接，跳过重复初始化')
      return
    }

    try {
      connectionStatus.value = ConnectionStatus.CONNECTING
      connectionError.value = null
      user.value = u

      logService.log('初始化 WebSocket 连接:' + u.uid)

      const loginUserStore = useLoginUserStore()
      await webSocketClient.init(u.uid, loginUserStore.loginToken || '', {
        connectedHandler: connectedHandler,
        messageHandler: messageHandler,
        eventHandler: eventHandler,
        voiceCallHandler: voiceCallHandler,
        shareHandler: shareHandler,
      })

      connectionStatus.value = ConnectionStatus.CONNECTED
      logService.log('WebSocket 连接成功')
    } catch (error: any) {
      logService.error(error, true, 'WebSocket 连接失败')
      connectionError.value = error instanceof Error ? error.message : '连接失败'
      connectionStatus.value = ConnectionStatus.DISCONNECTED
    } finally {
      logService.log('WebSocket 连接状态:', connectionStatus.value)
    }
  }

  // 断开连接
  const disconnect = () => {
    try {
      logService.log('断开 WebSocket 连接')
      webSocketClient.disconnect()
      connectionStatus.value = ConnectionStatus.DISCONNECTED
      user.value = null
      connectionError.value = null
    } catch (error: any) {
      logService.error(error, false, '断开 WebSocket 连接失败')
    }
  }

  // 发送消息
  const sendMessage = (message: Message) => {
    if (connectionStatus.value !== ConnectionStatus.CONNECTED) {
      throw new Error('WebSocket 未连接')
    }
    return webSocketClient.send('/server/send-message', {
      uid: message.uid,
      from: {
        id: message.from.id,
        uid: message.from.uid,
        type: message.from.type,
      },
      to: { id: message.to.id, uid: message.to.uid, type: message.to.type },
      content: message.content,
      // 消息列回复：threadId 指向根消息；broadcast 决定推送范围（仅传输，不落库）
      threadId: message.threadId,
      broadcast: message.broadcast,
    })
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
    return webSocketClient.send('/server/chat.recall', request)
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

  // 重连
  const reconnect = () => {
    logService.log('1s后 重连 WebSocket 连接')
    if (user.value) {
      const currentUser = user.value
      disconnect()

      setTimeout(() => {
        connect(currentUser)
      }, 1000)
    }
  }

  return {
    user,
    connectionError,
    connectionStatus,
    connect,
    reconnect,
    disconnect,
    //属性设定: 当前打开的聊天对象
    setCurrentViewingUid,
    //监听ws事件
    subscribe,
    //发送ws事件
    sendMessage,
    sendReadReceipt,
    sendRecallRequest,
    sendVoiceCall,
    sendShare,
  }
})
