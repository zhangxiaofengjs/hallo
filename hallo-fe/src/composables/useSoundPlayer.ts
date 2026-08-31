// 统一声音播放器：内部集中管理全部提示音，对外开放统一的 play(Sound.X) / stop(Sound.X) 接口。
//
// 各业务侧调用：
//   - play(Sound.Ring)：语音通话回铃/来电（ringtone.mp3，循环播放）
//   - play(Sound.ShareRing)：屏幕分享等待提示（ding.mp3，循环播放）
//   - play(Sound.End)：通话/分享结束音（ringend.mp3，只播一遍）
//
// 铃声文件放 public/audio/ 下（开发/生产都会从根路径原样提供）。
// 每种声音持有独立的 audio 元素与定时器，互不干扰，
// 语音通话与屏幕分享的等待音可同时存在。
import { Sound } from '@/enums/soundEnum'

// 播完一遍后的停顿时长（仅循环音使用）
const REPEAT_DELAY_MS = 1000

const SOUND_URLS: Record<Sound, string> = {
  [Sound.Ring]: '/audio/ringtone.mp3',
  [Sound.ShareRing]: '/audio/ding.mp3',
  [Sound.End]: '/audio/ringend.mp3',
}

interface SoundPlayer {
  play: () => void
  stop: () => void
}

// 单个声音播放器：循环音"完整播完一遍 → 停顿 1 秒 → 重播"模拟铃声间隔；
// 结束音只播一遍，不循环。
function createPlayer(sound: Sound): SoundPlayer {
  const url = SOUND_URLS[sound]
  const looping = sound !== Sound.End
  let audioEl: HTMLAudioElement | null = null
  let repeatTimer: number | null = null
  let shouldRepeat = false

  const clearRepeatTimer = () => {
    if (repeatTimer !== null) {
      clearTimeout(repeatTimer)
      repeatTimer = null
    }
  }

  const ensureElement = () => {
    if (!audioEl) {
      audioEl = new Audio(url)
      // 不依赖 loop：循环音自己控制"播完等待再重播"的节奏
      audioEl.loop = false
      audioEl.preload = 'auto'
      audioEl.onended = () => {
        if (shouldRepeat) {
          repeatTimer = window.setTimeout(() => {
            repeatTimer = null
            if (shouldRepeat) play()
          }, REPEAT_DELAY_MS)
        }
      }
      audioEl.onerror = () => {
        // 加载失败（文件缺失等）：复位内部状态，避免残留"播放中"标记
        shouldRepeat = false
      }
    }
    return audioEl
  }

  const play = () => {
    const el = ensureElement()
    // 若正处在两次之间的停顿，先取消，重新开始完整播放
    clearRepeatTimer()
    shouldRepeat = looping
    el.currentTime = 0
    const p = el.play()
    if (p !== undefined) {
      p.catch(() => {
        // 自动播放被浏览器拦截（来电由 WS 触发、非用户手势）。
        // 静默降级：面板已有视觉动画，不阻塞通话/分享流程。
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
  }

  return { play, stop }
}

// 模块级单例：全部声音共享同一组 audio 元素
const players: Record<Sound, SoundPlayer> = {
  [Sound.Ring]: createPlayer(Sound.Ring),
  [Sound.ShareRing]: createPlayer(Sound.ShareRing),
  [Sound.End]: createPlayer(Sound.End),
}

export function useSoundPlayer() {
  /** 播放提示音（Ring/ShareRing 循环播放；End 播一遍） */
  const play = (sound: Sound) => {
    players[sound].play()
  }

  /** 停止提示音（对 End 无副作用） */
  const stop = (sound: Sound) => {
    players[sound].stop()
  }

  return { play, stop, Sound }
}