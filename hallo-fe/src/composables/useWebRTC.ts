import systemConfigService from '@/services/systemConfigService'
import logService from '@/utils/logUtil'
import { ref } from 'vue'

// 麦克风采集约束
const AUDIO_CONSTRAINTS = {
  echoCancellation: true, // 回声消除：过滤扬声器回放的声音，防止对方听到自己的回声
  noiseSuppression: true, // 噪声抑制：压低背景噪音（键盘声、风扇声等）
  autoGainControl: true, // 自动增益控制：自动调节音量，离麦克风远时放大，近时压小
}

// ICE gathering 超时兜底（ms）：超时未 complete 则带当前已收集候选发出 SDP，避免 UI 悬挂
const GATHERING_TIMEOUT_MS = 4000

// 内置默认 ICE 服务器（后端 /api/system/config/ice-config 取不到时的兜底）：
// 公网 Google STUN，有外网时帮助收集 srflx 候选；够不着时只是不贡献候选。
// 真实 TURN/STUN 配置以后端管理后台「系统设置 → 通话设置」为准。
const DEFAULT_ICE_SERVERS: RTCIceServer[] = [
  { urls: 'stun:stun.l.google.com:19302' },
  { urls: 'stun:stun1.l.google.com:19302' },
]

// 运行时 ICE 服务器：优先从后端 SystemConfig 获取（管理后台「通话设置」可改，无需重建前端）。
// 后端取不到（未配置 / 接口异常 / 未登录）时回退到上面的内置公网 STUN。
let iceServers: RTCIceServer[] = DEFAULT_ICE_SERVERS
let iceServersLoaded: Promise<void> | null = null

// 诊断日志开关：打印 ICE 候选/状态迁移，用于定位"接通后无媒体/自动挂断"类问题，排查完可关
const ICE_DIAG = true

// 当前时间 HH:mm:ss.SSS，便于与信令日志（webSocketClient）的时间轴对齐
const diagNow = () => {
  const d = new Date()
  const p = (n: number, w = 2) => String(n).padStart(w, '0')
  return `${p(d.getHours())}:${p(d.getMinutes())}:${p(d.getSeconds())}.${p(d.getMilliseconds(), 3)}`
}

// 把完整 candidate 行压缩成 "ip:port (typ xxx)"，便于 console 阅读
const summarizeCandidate = (candidate: string): string => {
  const parts = candidate.split(' ')
  return parts.length >= 8 ? `${parts[4]}:${parts[5]} (${parts[7]})` : candidate
}

// SDP 内嵌候选数（a=candidate: 行数）
const countSdpCandidates = (sdp: string): number => (sdp.match(/a=candidate:/g) || []).length

// 从后端 SystemConfig 获取 ICE 服务器（结果缓存，只拉一次）：成功则替换 iceServers，
// 失败/为空则保持内置默认 STUN。仅在发起/接听通话时调用，此时已登录、有 Bearer token。
const ensureIceServers = (): Promise<void> => {
  if (iceServersLoaded) return iceServersLoaded
  iceServersLoaded = (async () => {
    try {
      const fetched = await systemConfigService.getIceConfig()
      if (Array.isArray(fetched) && fetched.length > 0) {
        iceServers = fetched
        logService.log(
          `[ICE ${diagNow()}] 已从后端加载 iceServers（${fetched.length} 个）：${fetched
            .map((s) => (Array.isArray(s.urls) ? s.urls.join(', ') : s.urls))
            .join(' | ')}`
        )
      } else {
        logService.log(`[ICE ${diagNow()}] 后端未返回 iceServers，使用内置默认 STUN`)
      }
    } catch (e) {
      logService.log(`[ICE ${diagNow()}] 后端获取 iceServers 失败，使用内置默认 STUN: ${String(e)}`)
    }
  })()
  return iceServersLoaded
}

// ICE 诊断插桩：用 addEventListener 挂日志，不覆盖 onconnectionstatechange（业务回调在 watchConnectionState 里）
const attachDiagnostics = (pc: RTCPeerConnection) => {
  if (!ICE_DIAG) return
  pc.addEventListener('icecandidate', (event) => {
    const candidate = event.candidate
    logService.log(
      `[ICE ${diagNow()}] 收集候选: ${candidate ? summarizeCandidate(candidate.candidate) : '(结束)'}`
    )
  })
  pc.addEventListener('icegatheringstatechange', () => {
    logService.log(`[ICE ${diagNow()}] gathering 状态: ${pc.iceGatheringState}`)
  })
  pc.addEventListener('iceconnectionstatechange', () => {
    logService.log(`[ICE ${diagNow()}] iceConnection 状态: ${pc.iceConnectionState}`)
  })
  pc.addEventListener('connectionstatechange', () => {
    logService.log(`[ICE ${diagNow()}] connection 状态: ${pc.connectionState}`)
  })
  pc.addEventListener('signalingstatechange', () => {
    logService.log(`[ICE ${diagNow()}] signaling 状态: ${pc.signalingState}`)
  })
}

// 选中候选对诊断：接通后打印媒体实际走的候选（host/srflx/relay），
// 出现 relay 即证明媒体经过 TURN 中继（coturn）。fire-and-forget，不影响业务回调。
const logSelectedCandidatePair = (pc: RTCPeerConnection) => {
  pc.getStats()
    .then((stats: any) => {
      const pair: any = [...stats.values()].find((s: any) => s.type === 'candidate-pair' && s.nominated)
      if (!pair) return
      const byId = new Map<string, any>()
      stats.forEach((s: any) => byId.set(s.id, s))
      const fmt = (c: any) => (c ? `${c.candidateType}:${c.ip}:${c.port}` : '?')
      const local = byId.get(pair.localCandidateId)
      const remote = byId.get(pair.remoteCandidateId)
      logService.log(
        `[ICE ${diagNow()}] 选中候选对: local=${fmt(local)} remote=${fmt(remote)}` +
          `（relay=走 coturn 中继，srflx=公网直连，host=内网直连）`
      )
    })
    .catch(() => {})
}

export interface WebRTCConnectionCallbacks {
  onConnected?: () => void
  onFailed?: () => void
}

/**
 * WebRTC 原生 API 封装（仅音频、non-trickle ICE）
 *
 * iceServers 优先从后端 SystemConfig 获取（管理后台「通话设置」可改，无需重建前端），
 * 取不到时回退到内置的公网 Google STUN（见上方 DEFAULT_ICE_SERVERS）。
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
    logService.log(
      `[ICE ${diagNow()}] 创建 RTCPeerConnection（iceServers: ${iceServers.map((s) =>
        Array.isArray(s.urls) ? s.urls.join(', ') : s.urls
      ).join(' | ')}）`
    )
    if (peerConnection.value) {
      peerConnection.value.ontrack = null
      peerConnection.value.onconnectionstatechange = null
      peerConnection.value.close()
    }
    const pc = new RTCPeerConnection({ iceServers })
    attachDiagnostics(pc)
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
    // 先从后端拉取 ICE 配置（结果缓存；失败回退 Vite 默认）
    await ensureIceServers()
    // 建立连接
    const pc = createPeerConnection()
    localStream.value?.getTracks().forEach((track) => pc.addTrack(track, localStream.value!))
    // ontrack 必须在应用任何 SDP 前挂好：track 事件随 setRemoteDescription 触发，晚了会丢失
    attachRemoteAudio()
    const offer = await pc.createOffer()
    await pc.setLocalDescription(offer)
    await waitForIceGathering(pc)
    const sdp = pc.localDescription!.sdp
    logService.log(`[ICE ${diagNow()}] offer SDP 候选数: ${countSdpCandidates(sdp)}`)
    return sdp
  }

  // 被叫端：处理来到的 offer 并创建 answer（non-trickle）
  const handleIncomingOffer = async (sdp: string): Promise<string> => {
    // 先从后端拉取 ICE 配置（结果缓存；失败回退 Vite 默认）
    await ensureIceServers()
    logService.log(`[ICE ${diagNow()}] 收到远端 offer SDP 候选数: ${countSdpCandidates(sdp)}`)
    const pc = createPeerConnection()
    localStream.value?.getTracks().forEach((track) => pc.addTrack(track, localStream.value!))
    // ontrack 必须在 setRemoteDescription(offer) 之前挂好，否则会错过对端音频的 track 事件
    attachRemoteAudio()
    await pc.setRemoteDescription({ type: 'offer', sdp })
    const answer = await pc.createAnswer()
    await pc.setLocalDescription(answer)
    await waitForIceGathering(pc)
    const answerSdp = pc.localDescription!.sdp
    logService.log(`[ICE ${diagNow()}] answer SDP 候选数: ${countSdpCandidates(answerSdp)}`)
    return answerSdp
  }

  // 设置远端描述（主叫端收到 answer 时）
  const setRemoteDescription = async (sdp: string, type: RTCSdpType) => {
    if (peerConnection.value) {
      logService.log(`[ICE ${diagNow()}] 设置远端 ${type} SDP 候选数: ${countSdpCandidates(sdp)}`)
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
        // 打印媒体实际走的候选对（relay=走 coturn 中继）
        logSelectedCandidatePair(pc)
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
