import { useLoginUserStore } from '@/stores/loginUserStore'
import { defineStore } from 'pinia'
import { computed, ref, watch } from 'vue'

export interface AppNotification {
  id: string
  type: string
  icon: string
  content: string
  read: boolean
  createdAt: number
}

export const useNotificationStore = defineStore('notification-center', () => {
  const items = ref<AppNotification[]>([])
  const unreadItems = computed(() => items.value.filter((item) => !item.read))
  let sequence = 0

  const add = (notification: Pick<AppNotification, 'type' | 'icon' | 'content'>) => {
    items.value.unshift({
      ...notification,
      id: `notification-${Date.now()}-${++sequence}`,
      read: false,
      createdAt: Date.now(),
    })
  }

  const markRead = (id: string) => {
    const item = items.value.find((notification) => notification.id === id)
    if (item) item.read = true
  }

  const clear = () => {
    items.value = []
  }

  const loginUserStore = useLoginUserStore()
  watch(
    () => loginUserStore.user?.uid,
    (uid, oldUid) => {
      if (oldUid && uid !== oldUid) clear()
    }
  )

  return { items, unreadItems, add, markRead, clear }
})
