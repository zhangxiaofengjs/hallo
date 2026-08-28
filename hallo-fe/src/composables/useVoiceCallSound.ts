// 语音通话提示音：拨打中 / 来电时循环播放，接听或挂断后停止
//
// 铃声文件放 public/audio/ 下（开发/生产都会从根路径原样提供）。
// 换铃声只需改下面的 RING_SOUND_URL。
//
// 播放节奏：完整播完一遍 → 停顿 1 秒 → 重播，模拟电话铃声的间隔。
import { ref } from 'vue'

// 主叫（回铃音）与被叫（来电铃声）统一使用同一个铃声
const RING_SOUND_URL = '/audio/ringtone.mp3'
// 通话结束提示音（挂断 / 通话结束）只播一遍
const RING_END_URL = '/audio/ringend.mp3'

// 播完一遍后的停顿时长
const REPEAT_DELAY_MS = 1000

let audioEl: HTMLAudioElement | null = null
let endAudioEl: HTMLAudioElement | null = null
let repeatTimer: number | null = null
let shouldRepeat = false
const isPlaying = ref(false)

const clearRepeatTimer = () => {
  if (repeatTimer !== null) {
    clearTimeout(repeatTimer)
    repeatTimer = null
  }
}

const ensureElement = () => {
  if (!audioEl) {
    audioEl = new Audio(RING_SOUND_URL)
    // 不依赖 loop：自己控制"播完等待再重播"的节奏
    audioEl.loop = false
    audioEl.preload = 'auto'
    audioEl.onended = () => {
      isPlaying.value = false
      // 播放完毕，等待片刻后从头重播
      if (shouldRepeat) {
        repeatTimer = window.setTimeout(() => {
          repeatTimer = null
          if (shouldRepeat) play()
        }, REPEAT_DELAY_MS)
      }
    }
    audioEl.onerror = () => {
      // 加载失败（文件缺失等）：复位内部状态，避免残留"播放中"标记
      isPlaying.value = false
      shouldRepeat = false
    }
  }
  return audioEl
}

const play = () => {
  const el = ensureElement()
  // 若正处在两次之间的停顿，先取消，重新开始完整播放
  clearRepeatTimer()
  shouldRepeat = true
  el.currentTime = 0
  const p = el.play()
  if (p !== undefined) {
    p.then(() => {
      isPlaying.value = true
    }).catch(() => {
      // 自动播放被浏览器拦截（来电由 WS 触发、非用户手势）。
      // 静默降级：面板已有视觉动画，不阻塞通话流程。
      isPlaying.value = false
      shouldRepeat = false
    })
  }
}

const stop = () => {
  shouldRepeat = false
  clearRepeatTimer()
  if (audioEl) {
    audioEl.pause()
    audioEl.currentTime = 0
  }
  isPlaying.value = false
}

// 通话结束提示音：只播一遍，不循环
const playEnd = () => {
  if (!endAudioEl) {
    endAudioEl = new Audio(RING_END_URL)
    endAudioEl.preload = 'auto'
    endAudioEl.onerror = () => {
      // 加载失败（文件缺失等）：静默忽略
    }
  }
  endAudioEl.currentTime = 0
  const p = endAudioEl.play()
  if (p !== undefined) p.catch(() => {})
}

export function useVoiceCallSound() {
  return { play, stop, playEnd, isPlaying }
}
