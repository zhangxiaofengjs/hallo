import { useElapsedTimer } from '@/composables/useElapsedTimer'
import { useSoundPlayer } from '@/composables/useSoundPlayer'
import { globalToast } from '@/composables/useToast'
import { useWebRTC } from '@/composables/useWebRTC'
import { Sound } from '@/enums/soundEnum'
import { UserEnum } from '@/enums/userEnum'
import { VoiceCallState } from '@/enums/voiceCallEnum'
import userService from '@/services/userService'
import voiceCallService from '@/services/voiceCallService'
import { useLoginUserStore } from '@/stores/loginUserStore'
import { useWebSocketStore } from '@/stores/websocketStore'
import type { User } from '@/types/user'
import type { VoiceCallEvent, VoiceCallPeer } from '@/types/voiceCall'
import logService from '@/utils/logUtil'
import { defineStore } from 'pinia'
import { computed, ref, watch } from 'vue'

export const useVoiceCallStore = defineStore('voiceCall', () => {
  const loginUserStore = useLoginUserStore()
  const websocketStore = useWebSocketStore()
  const webRTC = useWebRTC()
  const ringSound = useSoundPlayer()

  // ===== 状态 =====
  const state = ref<VoiceCallState>(VoiceCallState.IDLE)
  const callUid = ref<string | null>(null)
  const callToken = ref<string | null>(null)
  const peer = ref<VoiceCallPeer | null>(null)
  const muted = ref(false)
  // 是否切换到小窗（接通后默认大窗口，由用户在通话中自行切换）
  const minimized = ref(false)
  const elapsedTimer = useElapsedTimer()

  // 来电 offer 的 SDP（被叫端接听时创建 answer 用）
  let incomingSdp: string | null = null

  const isInCall = computed(() => state.value !== VoiceCallState.IDLE)

  // ===== 铃声：拨打中 / 来电循环播放，接通或结束即停（挂断/拒绝/取消都会走到 IDLE） =====
  watch(state, (s) => {
    if (s === VoiceCallState.OUTGOING || s === VoiceCallState.INCOMING) {
      ringSound.play(Sound.Ring)
    } else {
      ringSound.stop(Sound.Ring)
    }
  })

  // ===== 本地清理（关麦克风、关连接、复位状态） =====
  const cleanup = () => {
    // 通话结束提示音：仅在确有进行中的通话（非空闲）时播出
    if (state.value !== VoiceCallState.IDLE) {
      ringSound.play(Sound.End)
    }
    elapsedTimer.stop()
    webRTC.hangup()
    state.value = VoiceCallState.IDLE
    callUid.value = null
    callToken.value = null
    peer.value = null
    muted.value = false
    minimized.value = false
    incomingSdp = null
  }

  // ===== 发送信令（客户端 → 服务器） =====
  const sendSignal = (
    type: 'offer' | 'answer' | 'reject' | 'hangup',
    extra: { sdp?: string; networkError?: boolean } = {}
  ) => {
    if (!callUid.value || !callToken.value) return
    websocketStore.sendVoiceCall(type, {
      callUid: callUid.value,
      fromUid: loginUserStore.user?.uid ?? '',
      callToken: callToken.value,
      ...extra,
    })
  }

  // ===== 连接状态回调 =====
  const onConnected = () => {
    if (
      state.value === VoiceCallState.OUTGOING ||
      state.value === VoiceCallState.INCOMING ||
      state.value === VoiceCallState.CONNECTING
    ) {
      state.value = VoiceCallState.CONNECTED
      elapsedTimer.start()
    }
  }
  const onConnectionFailed = () => {
    if (state.value === VoiceCallState.IDLE) return
    globalToast.error('无法连接')
    sendSignal('hangup', { networkError: true })
    cleanup()
  }

  const watchConnection = () => {
    webRTC.watchConnectionState({ onConnected, onFailed: onConnectionFailed })
  }

  // ===== 主叫端：发起通话 =====
  const makeCall = async (to: User) => {
    if (isInCall.value) {
      globalToast.warning('已有通话进行中')
      return
    }
    if (!to.id) {
      globalToast.error('无法发起通话')
      return
    }
    peer.value = to
    try {
      const data = await voiceCallService.initiate(to.id)
      if (data.calleeBusy) {
        peer.value = null
        globalToast.warning('对方忙')
        return
      }
      callUid.value = data.callUid
      callToken.value = data.callToken
      state.value = VoiceCallState.OUTGOING
      try {
        await webRTC.acquireMicrophone()
        const sdp = await webRTC.createOffer()
        watchConnection()
        sendSignal('offer', { sdp })
      } catch (error) {
        // 麦克风权限被拒等：本地取消，发 hangup 让服务端记"主叫取消"
        logService.error(error, false, '获取麦克风/创建 offer 失败')
        sendSignal('hangup')
        cleanup()
        globalToast.error('无法访问麦克风')
      }
    } catch (error) {
      peer.value = null
      globalToast.error(error instanceof Error && error.message ? error.message : '发起通话失败')
    }
  }

  // ===== 被叫端：来电（offer） =====
  const handleIncomingOffer = async (event: VoiceCallEvent) => {
    if (state.value !== VoiceCallState.IDLE) {
      logService.log('忽略来电 offer：已有通话进行中')
      return
    }
    state.value = VoiceCallState.INCOMING
    callUid.value = event.callUid
    callToken.value = event.callToken ?? null
    incomingSdp = event.sdp ?? null
    logService.log('来电 offer SDP:', incomingSdp ? '已接收' : '缺失')
    // 解析主叫身份（offer 事件仅携带 fromUid）
    if (event.fromUid) {
      try {
        peer.value = await userService.getUser(event.fromUid, UserEnum.USER)
      } catch {
        peer.value = { uid: event.fromUid, type: UserEnum.USER }
      }
    }
  }

  // ===== 被叫端：接听 =====
  const acceptCall = async () => {
    if (state.value !== VoiceCallState.INCOMING) return
    if (!incomingSdp) {
      logService.log('接听失败：来电 offer SDP 缺失，请检查浏览器控制台')
      globalToast.error('接听失败，请重试')
      return
    }
    // 记录本次接听对应的通话：等待期间对方可能挂断/取消（cleanup 会把 callUid 清空），
    // 或立刻来了新来电，此时旧的接听结果必须丢弃，不能误发 reject / 误报错误。
    const acceptingCallUid = callUid.value
    // 先同步切到"接通中"：UI 立刻提示接通中并移除接听按钮，
    // 同时利用入口守卫挡住重复点击（必须在 await 之前，否则挡不住）。
    // 待 ICE 连接建立后（onConnected）再转 CONNECTED。
    state.value = VoiceCallState.CONNECTING
    try {
      const stream = await webRTC.acquireMicrophone()
      // 取麦克风期间对方可能已挂断/取消：停掉刚拿到的流（不影响随后新通话的流），避免麦克风长开
      if (callUid.value !== acceptingCallUid) {
        webRTC.releaseLocalStream(stream)
        return
      }
      const sdp = await webRTC.handleIncomingOffer(
        incomingSdp,
        () => callUid.value !== acceptingCallUid
      )
      // 等待期间通话已结束/被替换：handleIncomingOffer 已自行清理，丢弃本次结果
      if (!sdp) return
      watchConnection()
      sendSignal('answer', { sdp })
    } catch (error) {
      // 通话已被结束/替换（cleanup 已复位状态）：静默丢弃这次失败
      if (callUid.value !== acceptingCallUid) return
      logService.error(error, false, '获取麦克风/创建 answer 失败')
      sendSignal('reject')
      cleanup()
      globalToast.error('无法访问麦克风')
    }
  }

  // ===== 被叫端：拒绝 =====
  const rejectCall = () => {
    if (state.value !== VoiceCallState.INCOMING) return
    sendSignal('reject')
    cleanup()
  }

  // ===== 挂断 / 取消 =====
  const hangupCall = () => {
    if (state.value === VoiceCallState.IDLE) return
    sendSignal('hangup')
    cleanup()
  }

  // ===== 静音切换 =====
  const toggleMute = () => {
    muted.value = !muted.value
    webRTC.localStream.value?.getAudioTracks().forEach((track) => {
      track.enabled = !muted.value
    })
  }

  // ===== 信令处理（服务器 → 客户端） =====
  const handleSignal = (event: VoiceCallEvent) => {
    logService.log('收到语音信令:', event.type, event.callUid)
    // 忽略与当前通话不匹配的过期事件
    if (callUid.value && event.callUid !== callUid.value) return

    switch (event.type) {
      case 'offer':
        handleIncomingOffer(event)
        break
      case 'answer':
        if (state.value !== VoiceCallState.OUTGOING) {
          logService.log('answer 信令忽略：当前状态不是 OUTGOING')
        } else if (!event.sdp) {
          logService.log('answer 信令忽略：SDP 缺失')
        } else {
          webRTC.setRemoteDescription(event.sdp, 'answer')
          // 状态保持 OUTGOING（UI 显示"接通中"），ICE 连接后转 CONNECTED
        }
        break
      case 'reject':
        if (state.value === VoiceCallState.OUTGOING) {
          globalToast.info('对方拒绝了通话')
          cleanup()
        }
        break
      case 'hangup':
        if (state.value !== VoiceCallState.IDLE) {
          globalToast.info(event.networkError ? '网络异常，通话结束' : '通话结束')
          cleanup()
        }
        break
      case 'cancel':
        if (
          state.value === VoiceCallState.INCOMING ||
          state.value === VoiceCallState.CONNECTING ||
          state.value === VoiceCallState.CONNECTED
        ) {
          cleanup()
        }
        break
      case 'missed':
        if (state.value === VoiceCallState.OUTGOING) {
          globalToast.info('对方未接听')
          cleanup()
        } else if (state.value === VoiceCallState.INCOMING) {
          cleanup()
        }
        break
    }
  }

  // ===== WS 重连对账 =====
  /**由于通话和ws是两路连接，有可能ws断了通话还继续，也有可能相反，因此再次接通ws时，看看有没有通话在继续。 */
  const reconcile = async () => {
    const myUid = loginUserStore.user?.uid
    if (!myUid) return
    try {
      const active = await voiceCallService.getActive()
      if (active && active.callUid) {
        if (!callUid.value) {
          // 本地空闲但服务端仍有进行中通话（断线期间本地已结束/刷新页面）→ 补发 hangup 结算
          websocketStore.sendVoiceCall('hangup', {
            callUid: active.callUid,
            fromUid: myUid,
            callToken: active.callToken,
          })
        } else if (active.callUid !== callUid.value) {
          // 服务端该通话已结束（对端在断线期间挂断）→ 结束本地
          cleanup()
        }
        // 否则：本地与服务端一致，维持通话（P2P 媒体不受 WS 断开影响）
      } else if (callUid.value) {
        // 本地在通话但服务端无进行中通话 → 结束本地
        cleanup()
      }
    } catch (error) {
      logService.error(error, false, '通话对账失败')
    }
  }

  // ===== 订阅（store 创建即生效；登出/disconnect 时由 websocketStore.disconnect 清空） =====
  websocketStore.subscribe((type, data) => {
    if (type === 'voiceCall' && data) handleSignal(data as VoiceCallEvent)
    if (type === 'connect') reconcile()
  })

  return {
    state,
    peer,
    muted,
    minimized,
    callSeconds: elapsedTimer.seconds,
    makeCall,
    acceptCall,
    rejectCall,
    hangupCall,
    toggleMute,
  }
})
