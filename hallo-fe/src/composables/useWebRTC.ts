import systemConfigService from '@/services/systemConfigService'
import logService from '@/utils/logUtil'
import { ref } from 'vue'

// 麦克风采集约束
const AUDIO_CONSTRAINTS = {
  echoCancellation: true, // 回声消除：过滤扬声器回放的声音，防止对方听到自己的回声
  noiseSuppression: true, // 噪声抑制：压低背景噪音（键盘声、风扇声等）
  autoGainControl: true, // 自动增益控制：自动调节音量，离麦克风远时放大，近时压小
}

// 共享 display 采集约束：不带音频（分享不需声音，避免 autoplay 拦截与带宽浪费）。
// 注意：不要施加 frameRate/宽高约束——VBS/核显环境下强约束可导致桌面捕获停帧黑屏（原始无约束抓屏正常）。
const DISPLAY_CONSTRAINTS: DisplayMediaStreamOptions = { audio: false }

// ICE gathering 超时兜底（ms）：超时未 complete 则带当前已收集候选发出 SDP，避免 UI 悬挂。
// 4s 足够覆盖 LAN 上可达的 STUN/TURN（实测毫秒级）；配置里若有跨网段不可达的服务器，
// 不再等它走完浏览器内部重传（可达 10s），最多等这么久即发出 SDP。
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

// pc.getStats() 的 RTCStatsReport 在 lib.dom 中的值类型是 any：这里按本文件实际读取的字段收窄，
// 避免在调用点散落 any/断言。字段都可选，未命中的统计项自然得到 undefined。
interface PeerStat {
  id: string
  type: string
  /** RTP 统计（outbound/inbound-rtp） */
  mediaType?: string
  bytesSent?: number
  framesSent?: number
  bytesReceived?: number
  framesReceived?: number
  frameWidth?: number
  frameHeight?: number
  /** 候选与候选对统计 */
  candidateType?: string
  ip?: string
  port?: number
  nominated?: boolean
  localCandidateId?: string
  remoteCandidateId?: string
}

// 媒体流诊断：打印发送/接收侧的 rtp 统计，判断"黑屏"是没出帧(framesSent/Received=0)还是渲染问题
const logMediaStats = async (pc: RTCPeerConnection, label: string): Promise<void> => {
  if (!ICE_DIAG) return
  try {
    const stats = [...(await pc.getStats()).values()] as PeerStat[]
    const sender = stats.find((s) => s.type === 'outbound-rtp' && s.mediaType === 'video')
    const receiver = stats.find((s) => s.type === 'inbound-rtp' && s.mediaType === 'video')
    logService.log(
      `[MEDIA ${label}] sender=${sender ? `bytes=${sender.bytesSent} frames=${sender.framesSent}` : '无视频发送'}` +
        ` receiver=${receiver ? `bytes=${receiver.bytesReceived} frames=${receiver.framesReceived} 尺寸=${receiver.frameWidth}x${receiver.frameHeight}` : '无视频接收'}`
    )
  } catch {
    /* 统计获取失败忽略 */
  }
}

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
    .then((report) => {
      const stats = [...report.values()] as PeerStat[]
      const pair = stats.find((s) => s.type === 'candidate-pair' && s.nominated)
      if (!pair) return
      const byId = new Map(stats.map((s) => [s.id, s]))
      const local = pair.localCandidateId ? byId.get(pair.localCandidateId) : undefined
      const remote = pair.remoteCandidateId ? byId.get(pair.remoteCandidateId) : undefined
      const fmt = (c?: PeerStat) => (c ? `${c.candidateType}:${c.ip}:${c.port}` : '?')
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

  // 远端媒体渲染元素（语音=<audio>，分享=<video>）；external 为 true 表示元素由调用方持有，hangup 只清 srcObject 不 remove
  let remoteMediaEl: HTMLAudioElement | HTMLVideoElement | null = null
  let remoteMediaExternal = false

  // answer 是否正在应用：signalingState 要等 setRemoteDescription 落地才会变化，
  // 挡不住同一 tick 内并发进入的两次调用，需要额外的同步标记做幂等。
  let answerApplying = false

  // 创建 RTCPeerConnection（关闭旧连接，不动 MediaStream）
  const createPeerConnection = (): RTCPeerConnection => {
    logService.log(
      `[ICE ${diagNow()}] 创建 RTCPeerConnection（iceServers: ${iceServers
        .map((s) => (Array.isArray(s.urls) ? s.urls.join(', ') : s.urls))
        .join(' | ')}）`
    )
    if (peerConnection.value) {
      peerConnection.value.ontrack = null
      peerConnection.value.onconnectionstatechange = null
      peerConnection.value.close()
    }
    const pc = new RTCPeerConnection({ iceServers })
    attachDiagnostics(pc)
    peerConnection.value = pc
    answerApplying = false
    return pc
  }

  // 获取本地麦克风
  const acquireMicrophone = async (): Promise<MediaStream> => {
    const stream = await navigator.mediaDevices.getUserMedia({ audio: AUDIO_CONSTRAINTS })
    localStream.value = stream
    return stream
  }

  // 释放指定的本地采集流（接听中途作废时用）：只停传入的流，
  // 且仅当它仍是当前 localStream 时才清空引用，避免误伤随后开始的新通话。
  const releaseLocalStream = (stream?: MediaStream | null) => {
    if (!stream) return
    stream.getTracks().forEach((track) => track.stop())
    if (localStream.value === stream) {
      localStream.value = null
    }
  }

  // 获取本机屏幕/窗口/标签页，监听视频轨 ended（用户关闭来源窗口）回调
  const acquireDisplayMedia = async (onTrackEnded?: () => void): Promise<MediaStream> => {
    const stream = await navigator.mediaDevices.getDisplayMedia(DISPLAY_CONSTRAINTS)
    localStream.value = stream
    const track = stream.getVideoTracks()[0]
    if (track && onTrackEnded) {
      track.onended = onTrackEnded
    }
    if (ICE_DIAG && track) {
      // videoWidth 不是 MediaStreamTrack 的标准属性（仅 Chromium 的桌面采集轨可能带），用交叉类型读取
      const videoWidth = (track as MediaStreamTrack & { videoWidth?: number }).videoWidth
      logService.log(
        `[MEDIA 采集] display track 状态=${track.readyState} enabled=${track.enabled} muted=${track.muted} ` +
          `settings=${JSON.stringify(track.getSettings?.() ?? {})} videoWidth=${videoWidth ?? 'n/a'}`
      )
    }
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
    // 先从后端拉取 ICE 配置（结果缓存；失败回退内置默认 STUN）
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
    logService.log(`[MEDIA offer] m 行: ${(sdp.match(/^m=/gm) || []).join(' | ')}`)
    return sdp
  }

  // 被叫端：处理来到的 offer 并创建 answer（non-trickle）。
  // isCancelled：等待期间通话/分享已被挂断或替换时返回 true。此时停止后续步骤，
  // 只清理本次创建的 PC 与隐藏音频元素，并返回 null（调用方直接丢弃），
  // 避免迟到的连接/麦克风泄漏，也避免误伤随后开始的新通话。
  const handleIncomingOffer = async (
    sdp: string,
    isCancelled?: () => boolean
  ): Promise<string | null> => {
    // 先从后端拉取 ICE 配置（结果缓存；失败回退内置默认 STUN）
    await ensureIceServers()
    if (isCancelled?.()) return null
    logService.log(`[ICE ${diagNow()}] 收到远端 offer SDP 候选数: ${countSdpCandidates(sdp)}`)
    const pc = createPeerConnection()
    let audioEl: HTMLAudioElement | null = null
    try {
      localStream.value?.getTracks().forEach((track) => pc.addTrack(track, localStream.value!))
      // ontrack 必须在 setRemoteDescription(offer) 之前挂好，否则会错过对端音频的 track 事件
      audioEl = attachRemoteAudio()
      if (isCancelled?.()) return null
      await pc.setRemoteDescription({ type: 'offer', sdp })
      if (isCancelled?.()) return null
      const answer = await pc.createAnswer()
      if (isCancelled?.()) return null
      await pc.setLocalDescription(answer)
      await waitForIceGathering(pc)
      if (isCancelled?.()) return null
      const answerSdp = pc.localDescription!.sdp
      logService.log(`[ICE ${diagNow()}] answer SDP 候选数: ${countSdpCandidates(answerSdp)}`)
      logService.log(`[MEDIA answer] m 行: ${(answerSdp.match(/^m=/gm) || []).join(' | ')}`)
      return answerSdp
    } finally {
      if (isCancelled?.()) {
        // 只回收本次创建的连接：期间若已开始新通话，peerConnection 已被替换，不能整个 hangup
        if (peerConnection.value === pc) {
          pc.ontrack = null
          pc.close()
          peerConnection.value = null
          remoteStream.value = null
        } else {
          pc.close()
        }
        if (audioEl) {
          if (remoteMediaEl === audioEl) {
            audioEl.srcObject = null
            audioEl.remove()
            remoteMediaEl = null
            remoteMediaExternal = false
          } else {
            // 新通话已挂上自己的元素；旧元素在 attachRemoteMedia 里已被移除，这里兜底
            audioEl.remove()
          }
        }
      }
    }
  }

  // 设置远端描述（主叫端收到 answer 时）。
  // answer 只允许在 have-local-offer 时应用：重复/迟到的 answer 直接忽略，
  // 避免 InvalidStateError: Called in wrong state: stable（表现为未捕获的 Promise 异常）。
  // answerApplying 用于挡住同一 tick 内并发进入的两次调用（此时 signalingState 尚未变化）。
  const setRemoteDescription = async (sdp: string, type: RTCSdpType) => {
    const pc = peerConnection.value
    if (!pc) return
    if (type === 'answer') {
      if (answerApplying || pc.signalingState !== 'have-local-offer') {
        logService.log(
          `[ICE ${diagNow()}] 忽略远端 ${type}：signalingState=${pc.signalingState}` +
            (answerApplying ? '（已有 answer 正在应用）' : '')
        )
        return
      }
      answerApplying = true
    }
    logService.log(`[ICE ${diagNow()}] 设置远端 ${type} SDP 候选数: ${countSdpCandidates(sdp)}`)
    try {
      await pc.setRemoteDescription({ type, sdp })
    } catch (error) {
      logService.error(error, false, `设置远端 ${type} 失败`)
    } finally {
      if (type === 'answer') answerApplying = false
    }
  }

  // 切换屏幕分享来源：用新采集的显示流替换当前 PC 上的视频轨（免重协商）
  const replaceWithTrack = async (newStream: MediaStream): Promise<void> => {
    const pc = peerConnection.value
    const track = newStream.getVideoTracks()[0]
    if (!pc || !track) return
    const sender = pc.getSenders().find((s) => s.track && s.track.kind === 'video')
    if (sender) {
      await sender.replaceTrack(track)
    } else {
      pc.addTrack(track, newStream)
    }
  }

  // 远端媒体绑定：ontrack → el.srcObject = stream
  const attachRemoteMedia = (el: HTMLAudioElement | HTMLVideoElement, external: boolean) => {
    const pc = peerConnection.value
    if (!pc) return
    if (remoteMediaEl && !remoteMediaExternal) {
      remoteMediaEl.srcObject = null
      remoteMediaEl.remove()
    }
    remoteMediaEl = el
    remoteMediaExternal = external
    pc.ontrack = (event) => {
      const stream = event.streams[0]
      if (stream) {
        logService.log(
          `[MEDIA ontrack] kind=${event.track?.kind} readyState=${event.track?.readyState} ` +
            `streamTracks=${stream
              .getTracks()
              .map((t) => `${t.kind}:${t.readyState}`)
              .join(',')}`
        )
        remoteStream.value = stream
        el.srcObject = stream
        const p = el.play?.()
        if (p !== undefined) p.catch(() => {})
      }
    }
  }

  // 语音通话：内部创建隐藏 <audio autoplay>，返回元素便于中途作废时定点移除
  const attachRemoteAudio = (): HTMLAudioElement => {
    const audio = document.createElement('audio')
    audio.autoplay = true
    audio.style.display = 'none'
    document.body.appendChild(audio)
    attachRemoteMedia(audio, false)
    return audio
  }

  // 屏幕分享：使用调用方提供的 <video>（用于全屏/控制）。
  // ontrack 可能在元素注册前已触发（setRemoteDescription 时），此时 remoteStream 已缓存，
  // 直接回放给元素，避免错过 track 导致黑屏。
  const attachRemoteVideo = (el: HTMLVideoElement) => {
    if (!peerConnection.value) return
    attachRemoteMedia(el, true)
    logService.log(
      `[MEDIA attachRemoteVideo] 缓存流=${!!remoteStream.value} el=${!!el} peerConnection=${!!peerConnection.value}`
    )
    if (remoteStream.value) {
      el.srcObject = remoteStream.value
      const p = el.play()
      if (p !== undefined) p.catch(() => {})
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
        // 接通后采集 rtp 统计（发送/接收帧数），定位黑屏
        logMediaStats(pc, '接通')
        setTimeout(() => logMediaStats(pc, '接通后1.5s'), 1500)
        callbacks.onConnected?.()
      } else if (state === 'failed') {
        callbacks.onFailed?.()
      }
    }
  }

  // 挂断清理：关闭 MediaStream tracks + 关闭 RTCPeerConnection + 移除远端音频
  const hangup = () => {
    answerApplying = false
    localStream.value?.getTracks().forEach((track) => track.stop())
    localStream.value = null
    remoteStream.value = null
    if (remoteMediaEl) {
      remoteMediaEl.srcObject = null
      if (!remoteMediaExternal) {
        remoteMediaEl.remove()
      }
      remoteMediaEl = null
      remoteMediaExternal = false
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
    acquireDisplayMedia,
    releaseLocalStream,
    attachRemoteVideo,
    createOffer,
    handleIncomingOffer,
    setRemoteDescription,
    replaceWithTrack,
    watchConnectionState,
    hangup,
  }
}
