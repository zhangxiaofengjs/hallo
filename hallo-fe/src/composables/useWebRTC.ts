import { ref } from 'vue'

// 麦克风采集约束
const AUDIO_CONSTRAINTS = {
  echoCancellation: true, // 回声消除：过滤扬声器回放的声音，防止对方听到自己的回声
  noiseSuppression: true, // 噪声抑制：压低背景噪音（键盘声、风扇声等）
  autoGainControl: true, // 自动增益控制：自动调节音量，离麦克风远时放大，近时压小
}

// ICE gathering 超时兜底（ms）：超时未 complete 则带当前已收集候选发出 SDP，避免 UI 悬挂
const GATHERING_TIMEOUT_MS = 4000

export interface WebRTCConnectionCallbacks {
  onConnected?: () => void
  onFailed?: () => void
}

/**
 * WebRTC 原生 API 封装（v1：仅音频、不配置 iceServers、non-trickle ICE）
 *
 * 不传 iceServers → ICE 仅收集 host candidates（局域网 IP）直连；
 * offer/answer 均在 gathering complete（或超时）后返回，SDP 自带全部候选。
 */
export function useWebRTC() {
  const peerConnection = ref<RTCPeerConnection | null>(null)
  const localStream = ref<MediaStream | null>(null)
  const remoteStream = ref<MediaStream | null>(null)

  // 远端音频播放元素（ontrack 后挂到 <audio autoplay>）
  let remoteAudioEl: HTMLAudioElement | null = null

  // 创建 RTCPeerConnection（关闭旧连接，不动 MediaStream）
  const createPeerConnection = (): RTCPeerConnection => {
    if (peerConnection.value) {
      peerConnection.value.ontrack = null
      peerConnection.value.onconnectionstatechange = null
      peerConnection.value.close()
    }
    const pc = new RTCPeerConnection({})
    peerConnection.value = pc
    return pc
  }

  // 获取本地麦克风
  const acquireMicrophone = async (): Promise<MediaStream> => {
    const stream = await navigator.mediaDevices.getUserMedia({ audio: AUDIO_CONSTRAINTS })
    localStream.value = stream
    return stream
  }

  // 等待 ICE gathering complete（带超时兜底）
  const waitForIceGathering = (pc: RTCPeerConnection): Promise<void> => {
    if (pc.iceGatheringState === 'complete') {
      return Promise.resolve()
    }
    return new Promise((resolve) => {
      const timer = setTimeout(() => {
        // 4秒后还没有完成，超时兜底
        pc.removeEventListener('icegatheringstatechange', check)
        resolve()
      }, GATHERING_TIMEOUT_MS)
      const check = () => {
        // 如果4秒内已经搞定，直接结束定时器返回
        if (pc.iceGatheringState === 'complete') {
          clearTimeout(timer)
          pc.removeEventListener('icegatheringstatechange', check)
          resolve()
        }
      }
      pc.addEventListener('icegatheringstatechange', check)
    })
  }

  // 主叫端：创建 offer（non-trickle：等 gathering complete 后返回 SDP）
  const createOffer = async (): Promise<string> => {
    // 建立连接
    const pc = createPeerConnection()
    localStream.value?.getTracks().forEach((track) => pc.addTrack(track, localStream.value!))
    // ontrack 必须在应用任何 SDP 前挂好：track 事件随 setRemoteDescription 触发，晚了会丢失
    attachRemoteAudio()
    const offer = await pc.createOffer()
    await pc.setLocalDescription(offer)
    await waitForIceGathering(pc)
    return pc.localDescription!.sdp
  }

  // 被叫端：处理来到的 offer 并创建 answer（non-trickle）
  const handleIncomingOffer = async (sdp: string): Promise<string> => {
    const pc = createPeerConnection()
    localStream.value?.getTracks().forEach((track) => pc.addTrack(track, localStream.value!))
    // ontrack 必须在 setRemoteDescription(offer) 之前挂好，否则会错过对端音频的 track 事件
    attachRemoteAudio()
    await pc.setRemoteDescription({ type: 'offer', sdp })
    const answer = await pc.createAnswer()
    await pc.setLocalDescription(answer)
    await waitForIceGathering(pc)
    return pc.localDescription!.sdp
  }

  // 设置远端描述（主叫端收到 answer 时）
  const setRemoteDescription = async (sdp: string, type: RTCSdpType) => {
    if (peerConnection.value) {
      await peerConnection.value.setRemoteDescription({ type, sdp })
    }
  }

  // 远端音频播放：ontrack → <audio autoplay>
  const attachRemoteAudio = () => {
    const pc = peerConnection.value
    if (!pc) return
    const audio = document.createElement('audio')
    audio.autoplay = true
    audio.style.display = 'none'
    document.body.appendChild(audio)
    remoteAudioEl = audio
    pc.ontrack = (event) => {
      const stream = event.streams[0]
      if (stream) {
        remoteStream.value = stream
        audio.srcObject = stream
        audio.play().catch(() => {
          // 自动播放被拦截（极少见：接听/发起点击已是用户手势）
        })
      }
    }
  }

  // 连接状态监听：connected/completed → onConnected；failed → onFailed
  const watchConnectionState = (callbacks: WebRTCConnectionCallbacks) => {
    const pc = peerConnection.value
    if (!pc) return
    pc.onconnectionstatechange = () => {
      // 部分 TS lib 版本的 RTCPeerConnectionState 不含 'completed'，用 string 规避收窄报错
      const state = pc.connectionState as string
      if (state === 'connected' || state === 'completed') {
        callbacks.onConnected?.()
      } else if (state === 'failed') {
        callbacks.onFailed?.()
      }
    }
  }

  // 挂断清理：关闭 MediaStream tracks + 关闭 RTCPeerConnection + 移除远端音频
  const hangup = () => {
    localStream.value?.getTracks().forEach((track) => track.stop())
    localStream.value = null
    remoteStream.value = null
    if (remoteAudioEl) {
      remoteAudioEl.srcObject = null
      remoteAudioEl.remove()
      remoteAudioEl = null
    }
    if (peerConnection.value) {
      peerConnection.value.ontrack = null
      peerConnection.value.onconnectionstatechange = null
      peerConnection.value.close()
      peerConnection.value = null
    }
  }

  return {
    localStream,
    acquireMicrophone,
    createOffer,
    handleIncomingOffer,
    setRemoteDescription,
    watchConnectionState,
    hangup,
  }
}
