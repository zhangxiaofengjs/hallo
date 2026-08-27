import { ref } from 'vue'

export function useElapsedTimer() {
  const seconds = ref(0)
  let timer: ReturnType<typeof setInterval> | null = null

  const start = () => {
    stop()
    seconds.value = 0
    timer = setInterval(() => {
      seconds.value++
    }, 1000)
  }

  const stop = () => {
    if (timer) {
      clearInterval(timer)
      timer = null
    }
  }

  return { seconds, start, stop }
}
