import { ConnectionStatus } from '@/enums/websocketEnum'
import { useSecondaryPanelStore } from '@/stores/secondaryPanelStore'
import type { Message, MessageRecallRequest } from '@/types/message'
import type { User } from '@/types/user'
import logService from '@/utils/logUtil'
import notificationUtil from '@/utils/notificationUtil'
import websocketService from '@/utils/websocketUtil'
import { defineStore } from 'pinia'
import { ref } from 'vue'

// 消息/事件订阅回调函数类型
type MessageSubscriber = (message: Message) => void
type EventSubscriber = (event: any) => void

export const useWebSocketStore = defineStore('websocket', () => {
  // 状态
  const connectionStatus = ref<ConnectionStatus>(ConnectionStatus.DISCONNECTED)
  // 当前连接用户
  const user = ref<User | null>(null)
  // 连接错误信息
  const connectionError = ref<string | null>(null)

  // 当前正在浏览的联系人 uid（用于桌面通知判断）
  const currentViewingUid = ref<string | null>(null)

  // 消息订阅者列表（聊天消息）
  const messageSubscribers = ref<Set<MessageSubscriber>>(new Set())
  // 事件订阅者列表（好友变化、群组变化等系统事件）
  const eventSubscribers = ref<Set<EventSubscriber>>(new Set())

  // 聊天消息分发函数
  const distributeMessage = (message: Message) => {
    logService.log('收到 WebSocket 消息:', message)

    // 是否是自己发送
    const isSelf = message.from.uid === user.value?.uid
    // 标签页可见 且 浏览器窗口有焦点 才算用户正在看
    const isActive = document.visibilityState === 'visible' && document.hasFocus()
    // 群聊时比较的是群 uid，单聊时比较的是发送者 uid
    const chatUid = message.to.type === 'group' ? message.to.uid : message.from.uid
    const isViewingChat = currentViewingUid.value === chatUid

    if (!isSelf) {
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

    // 通知所有订阅者
    messageSubscribers.value.forEach((subscriber) => {
      try {
        subscriber(message)
      } catch (error: any) {
        logService.error(error, false, '消息订阅者处理失败')
      }
    })
  }

  // 系统事件分发函数
  const distributeEvent = (event: any) => {
    logService.log('收到 WebSocket 事件:', event)

    eventSubscribers.value.forEach((subscriber) => {
      try {
        subscriber(event)
      } catch (error: any) {
        logService.error(error, false, '事件订阅者处理失败')
      }
    })
  }

  // 订阅聊天消息
  const subscribeMessage = (callback: MessageSubscriber) => {
    messageSubscribers.value.add(callback)
    logService.log('添加消息订阅者，当前订阅者数量:', messageSubscribers.value.size)

    // 返回取消订阅函数
    return () => {
      messageSubscribers.value.delete(callback)
      logService.log('移除消息订阅者，当前订阅者数量:', messageSubscribers.value.size)
    }
  }

  // 订阅系统事件
  const subscribeEvent = (callback: EventSubscriber) => {
    eventSubscribers.value.add(callback)
    logService.log('添加事件订阅者，当前订阅者数量:', eventSubscribers.value.size)

    // 返回取消订阅函数
    return () => {
      eventSubscribers.value.delete(callback)
      logService.log('移除事件订阅者，当前订阅者数量:', eventSubscribers.value.size)
    }
  }

  // 初始化 WebSocket 连接
  const initConnection = async (u: User) => {
    if (connectionStatus.value === ConnectionStatus.CONNECTED && user.value?.uid === u.uid) {
      logService.log('WebSocket 已连接，跳过重复初始化')
      return
    }

    try {
      connectionStatus.value = ConnectionStatus.CONNECTING
      connectionError.value = null
      user.value = u

      logService.log('初始化 WebSocket 连接:' + u.uid)

      await websocketService.init(u.uid, distributeMessage, distributeEvent)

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
      websocketService.disconnect()
      connectionStatus.value = ConnectionStatus.DISCONNECTED
      user.value = null
      connectionError.value = null
      // 清空所有订阅者
      messageSubscribers.value.clear()
      eventSubscribers.value.clear()
    } catch (error: any) {
      logService.error(error, false, '断开 WebSocket 连接失败')
    }
  }

  // 发送消息
  const sendMessage = (message: Message) => {
    if (connectionStatus.value !== ConnectionStatus.CONNECTED) {
      throw new Error('WebSocket 未连接')
    }
    return websocketService.sendMessage(message)
  }

  // 发送已读回执
  const sendReadReceipt = (
    fromUid: string,
    toUid: string,
    targetType: string,
    lastReadMessageId?: number
  ) => {
    if (connectionStatus.value === ConnectionStatus.CONNECTED) {
      websocketService.sendReadReceipt(fromUid, toUid, targetType, lastReadMessageId)
    }
  }

  // 撤回消息
  const sendRecallRequest = (request: MessageRecallRequest) => {
    if (connectionStatus.value !== ConnectionStatus.CONNECTED) {
      throw new Error('WebSocket 未连接')
    }
    return websocketService.sendRecallRequest(request)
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
        initConnection(currentUser)
      }, 1000)
    }
  }

  // 清理连接状态
  const cleanup = () => {
    logService.log('清理 WebSocket 连接状态')

    disconnect()
    connectionStatus.value = ConnectionStatus.DISCONNECTED
    connectionError.value = null
  }

  return {
    // 状态
    user,
    connectionError,
    connectionStatus,

    // 方法
    initConnection,
    disconnect,
    sendMessage,
    sendReadReceipt,
    sendRecallRequest,
    setCurrentViewingUid,
    reconnect,
    cleanup,
    subscribeMessage,
    subscribeEvent,
  }
})
