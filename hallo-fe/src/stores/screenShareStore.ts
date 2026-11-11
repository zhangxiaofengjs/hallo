import { useElapsedTimer } from '@/composables/useElapsedTimer'
import { globalToast } from '@/composables/useToast'
import { useSoundPlayer } from '@/composables/useSoundPlayer'
import { useWebRTC } from '@/composables/useWebRTC'
import { UserEnum } from '@/enums/userEnum'
import { Sound } from '@/enums/soundEnum'
import { ScreenShareState } from '@/enums/screenShareEnum'
import userService from '@/services/userService'
import screenShareService from '@/services/screenShareService'
import { useLoginUserStore } from '@/stores/loginUserStore'
import { useWebSocketStore } from '@/stores/websocketStore'
import type { User } from '@/types/user'
import type { SharePeer, ShareSignalEvent } from '@/types/screenShare'
import logService from '@/utils/logUtil'
import { defineStore } from 'pinia'
import { computed, ref, watch } from 'vue'

export const useScreenShareStore = defineStore('screenShare', () => {
  const loginUserStore = useLoginUserStore()
  const websocketStore = useWebSocketStore()
  const webRTC = useWebRTC()
  const shareSound = useSoundPlayer()

  // ===== 状态 =====
  const state = ref<ScreenShareState>(ScreenShareState.IDLE)
  const shareUid = ref<string | null>(null)
  const shareToken = ref<string | null>(null)
  const peer = ref<SharePeer | null>(null)
  const isSharer = ref(false)
  const paused = ref(false)
  const localStream = webRTC.localStream
  const elapsedTimer = useElapsedTimer()

  // 来电 offer 的 SDP（观看方接受时创建 answer 用）
  let incomingSdp: string | null = null

  const isInShare = computed(() => state.value !== ScreenShareState.IDLE)

  // ===== 铃声：邀请中 / 来电循环播放（等待提示用 ding.mp3），接通或结束即停（镜像 voiceCallStore 的 watch） =====
  watch(state, (s) => {
    if (s === ScreenShareState.OUTGOING || s === ScreenShareState.INCOMING) {
      shareSound.play(Sound.ShareRing)
    } else {
      shareSound.stop(Sound.ShareRing)
    }
  })

  // ===== 本地清理 =====
  const cleanup = () => {
    if (state.value !== ScreenShareState.IDLE) {
      shareSound.play(Sound.End)
    }
    elapsedTimer.stop()
    webRTC.hangup()
    state.value = ScreenShareState.IDLE
    shareUid.value = null
    shareToken.value = null
    peer.value = null
    isSharer.value = false
    paused.value = false
    incomingSdp = null
  }

  const sendSignal = (
    type: 'offer' | 'answer' | 'reject' | 'hangup',
    extra: { sdp?: string; networkError?: boolean } = {}
  ) => {
    if (!shareUid.value || !shareToken.value) return
    websocketStore.sendShare(type, {
      shareUid: shareUid.value,
      fromUid: loginUserStore.user?.uid ?? '',
      shareToken: shareToken.value,
      ...extra,
    })
  }

  // ===== 连接状态回调 =====
  const onConnected = () => {
    if (
      state.value === ScreenShareState.OUTGOING ||
      state.value === ScreenShareState.INCOMING ||
      state.value === ScreenShareState.CONNECTING
    ) {
      state.value = ScreenShareState.CONNECTED
      elapsedTimer.start()
    }
  }
  const onConnectionFailed = () => {
    if (state.value === ScreenShareState.IDLE) return
    globalToast.error('无法连接')
    sendSignal('hangup', { networkError: true })
    cleanup()
  }

  const watchConnection = () => {
    webRTC.watchConnectionState({ onConnected, onFailed: onConnectionFailed })
  }

  // ===== 分享方：发起分享 =====
  const startShare = async (to: User) => {
    if (isInShare.value) {
      globalToast.warning('已有分享进行中')
      return
    }
    if (!to.id) {
      globalToast.error('无法发起分享')
      return
    }
    peer.value = to
    try {
      const data = await screenShareService.initiate(to.id)
      if (data.calleeBusy) {
        peer.value = null
        globalToast.warning('对方正在共享中')
        return
      }
      shareUid.value = data.shareUid
      shareToken.value = data.shareToken
      isSharer.value = true
      state.value = ScreenShareState.CONNECTING
      try {
        const stream = await webRTC.acquireDisplayMedia(() => {
          // 用户关闭分享源窗口：自动结束
          hangupShare()
        })
        const sdp = await webRTC.createOffer()
        watchConnection()
        sendSignal('offer', { sdp })
        state.value = ScreenShareState.OUTGOING
        void stream
      } catch (error) {
        logService.error(error, false, '获取屏幕/创建 offer 失败')
        sendSignal('hangup')
        cleanup()
        globalToast.error('无法访问屏幕')
      }
    } catch (error) {
      peer.value = null
      globalToast.error(error instanceof Error && error.message ? error.message : '发起分享失败')
    }
  }

  // ===== 观看方：收到邀请（offer） =====
  const handleIncomingOffer = async (event: ShareSignalEvent) => {
    if (state.value !== ScreenShareState.IDLE) {
      logService.log('忽略分享邀请：已有分享进行中')
      return
    }
    state.value = ScreenShareState.INCOMING
    shareUid.value = event.shareUid
    shareToken.value = event.shareToken ?? null
    isSharer.value = false
    incomingSdp = event.sdp ?? null
    logService.log('分享邀请 SDP:', incomingSdp ? '已接收' : '缺失')
    // 解析分享方身份（offer 事件仅携带 fromUid）
    if (event.fromUid) {
      try {
        const u = await userService.getUser(event.fromUid, UserEnum.USER)
        peer.value = { uid: u.uid, type: UserEnum.USER, nickname: u.nickname, avatar: u.avatar }
      } catch {
        peer.value = { uid: event.fromUid, type: UserEnum.USER }
      }
    }
  }

  // ===== 观看方：接受 =====
  // 重入锁：state 要等 answer 创建完成才切 CONNECTING，这里同步占位挡住重复调用
  // （UI 的 accepting 是第一道防线，store 自身也要能自保）。
  let accepting = false
  const acceptShare = async () => {
    if (accepting) return
    if (state.value !== ScreenShareState.INCOMING) return
    if (!incomingSdp) {
      logService.log('接受失败：邀请 offer SDP 缺失')
      globalToast.error('接受失败，请重试')
      return
    }
    // 记录本次接受对应的分享：等待期间对方可能挂断/取消（cleanup 会把 shareUid 清空），
    // 或立刻来了新邀请，此时旧的结果必须丢弃，不能误发 answer/reject、误报错误。
    const acceptingShareUid = shareUid.value
    accepting = true
    try {
      const sdp = await webRTC.handleIncomingOffer(
        incomingSdp,
        () => shareUid.value !== acceptingShareUid
      )
      // 等待期间分享已结束/被替换：handleIncomingOffer 已自行清理，丢弃本次结果
      if (!sdp) return
      watchConnection()
      sendSignal('answer', { sdp })
      state.value = ScreenShareState.CONNECTING
    } catch (error) {
      // 分享已被结束/替换（cleanup 已复位状态）：静默丢弃这次失败
      if (shareUid.value !== acceptingShareUid) return
      logService.error(error, false, '创建 answer 失败')
      sendSignal('reject')
      cleanup()
      globalToast.error('接受失败')
    } finally {
      accepting = false
    }
  }

  // ===== 观看方：拒绝 =====
  const rejectShare = () => {
    if (state.value !== ScreenShareState.INCOMING) return
    sendSignal('reject')
    cleanup()
  }

  // ===== 挂断 / 取消（双端） =====
  const hangupShare = () => {
    if (state.value === ScreenShareState.IDLE) return
    sendSignal('hangup')
    cleanup()
  }

  // ===== 暂停/继续（分享方） =====
  const togglePause = () => {
    paused.value = !paused.value
    localStream.value?.getVideoTracks().forEach((track) => {
      track.enabled = !paused.value
    })
  }

  // ===== 切换来源（分享方，免重协商） =====
  const switchSource = async () => {
    if (!isSharer.value) return
    // 先记录旧来源流：切换成功后须停止其轨道，否则 Chrome 会残留旧的"正在共享"指示条（出现两条）
    const previous = localStream.value
    try {
      const newStream = await webRTC.acquireDisplayMedia(() => {
        hangupShare()
      })
      await webRTC.replaceWithTrack(newStream)
      // 切换成功后再停止旧来源轨道（置于 replaceWithTrack 之后，避免中途停掉旧画面）
      previous?.getTracks().forEach((track) => {
        track.onended = null
        track.stop()
      })
    } catch {
      // 用户取消选择器：保持原来源，不处理
    }
  }

  // ===== 观看方：注册远端视频渲染元素 =====
  const attachRemoteVideoElement = (el: HTMLVideoElement) => {
    webRTC.attachRemoteVideo(el)
  }

  // ===== 信令处理（服务器 → 客户端） =====
  const handleSignal = (event: ShareSignalEvent) => {
    logService.log('收到分享信令:', event.type, event.shareUid)
    if (shareUid.value && event.shareUid !== shareUid.value) return

    switch (event.type) {
      case 'offer':
        handleIncomingOffer(event)
        break
      case 'answer':
        if (state.value !== ScreenShareState.OUTGOING) {
          logService.log('answer 信令忽略：当前状态不是 OUTGOING')
        } else if (!event.sdp) {
          logService.log('answer 信令忽略：SDP 缺失')
        } else {
          webRTC.setRemoteDescription(event.sdp, 'answer')
        }
        break
      case 'reject':
        if (state.value === ScreenShareState.OUTGOING) {
          globalToast.info('对方拒绝了分享')
          cleanup()
        }
        break
      case 'cancel':
        if (state.value !== ScreenShareState.IDLE) {
          cleanup()
        }
        break
      case 'hangup':
        if (state.value !== ScreenShareState.IDLE) {
          globalToast.info(event.networkError ? '网络异常，分享结束' : '分享已结束')
          cleanup()
        }
        break
      case 'missed':
        if (state.value === ScreenShareState.OUTGOING) {
          globalToast.info('对方未接受')
          cleanup()
        } else if (state.value === ScreenShareState.INCOMING) {
          globalToast.info('邀请已超时')
          cleanup()
        }
        break
    }
  }

  // ===== WS 重连对账 =====
  const reconcile = async () => {
    const myUid = loginUserStore.user?.uid
    if (!myUid) return
    try {
      const active = await screenShareService.getActive()
      if (active && active.shareUid) {
        if (!shareUid.value) {
          websocketStore.sendShare('hangup', {
            shareUid: active.shareUid,
            fromUid: myUid,
            shareToken: active.shareToken,
          })
        } else if (active.shareUid !== shareUid.value) {
          cleanup()
        }
      } else if (shareUid.value) {
        cleanup()
      }
    } catch (error) {
      logService.error(error, false, '分享对账失败')
    }
  }

  // ===== 订阅 (store 创建即生效) =====
  websocketStore.subscribe((type, data) => {
    if (type === 'screenshare' && data) handleSignal(data as ShareSignalEvent)
    if (type === 'connect') reconcile()
  })

  return {
    state,
    peer,
    isSharer,
    paused,
    localStream,
    shareSeconds: elapsedTimer.seconds,
    startShare,
    acceptShare,
    rejectShare,
    hangupShare,
    togglePause,
    switchSource,
    attachRemoteVideoElement,
  }
})
