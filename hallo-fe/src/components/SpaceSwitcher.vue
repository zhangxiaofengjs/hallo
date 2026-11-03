<template>
  <div class="space-strip">
    <!-- 只有一个空间：无切换意义，直接显示「头像 + 名称」 -->
    <div v-if="spaces.length === 1" class="space-single">
      <Avatar class="space-avatar" size="28" :text="spaces[0].name" :avatar="spaces[0].avatar" />
      <span class="space-single__name">{{ spaces[0].name }}</span>
    </div>
    <!-- 多个空间：头像行，点击切换 -->
    <template v-else>
      <v-tooltip
        v-for="space in spaces"
        :key="space.spaceUid"
        location="bottom"
        :delay="400"
        content-class="space-tooltip"
      >
        <template #activator="{ props }">
          <button
            type="button"
            v-bind="props"
            class="space-avatar-btn"
            :class="{ 'space-avatar-btn--active': space.spaceUid === activeSpaceUid }"
            :disabled="!!pendingSpaceUid"
            @click="handleSwitch(space.spaceUid)"
          >
            <Avatar
              class="space-avatar"
              size="32"
              :text="space.name"
              :avatar="space.avatar"
              :class="{ 'space-avatar--active': space.spaceUid === activeSpaceUid }"
            />
            <!-- 未读指示线：该空间有未读时画在头像下方 -->
            <span v-if="unreadOf(space.spaceUid) > 0" class="space-avatar-btn__unread-line" />
            <!-- 切换中的进度环：只罩在被点的那一个头像上 -->
            <v-progress-circular
              v-if="space.spaceUid === pendingSpaceUid"
              class="space-avatar-btn__spinner"
              indeterminate
              size="34"
              width="2"
              color="primary"
            />
          </button>
        </template>
        <span>{{ space.name }}</span>
      </v-tooltip>
    </template>
  </div>
</template>

<script setup lang="ts">
  import Avatar from '@/components/Avatar.vue'
  import { UserEventTypeEnum } from '@/enums/eventTypeEnum'
  import loginService from '@/services/loginService'
  import { useLoginUserStore } from '@/stores/loginUserStore'
  import { useUnreadSpaceStore } from '@/stores/unreadSpaceStore'
  import { useWebSocketStore } from '@/stores/websocketStore'
  import logService from '@/utils/logUtil'
  import { storeToRefs } from 'pinia'
  import { computed, onMounted, onUnmounted, ref } from 'vue'
  import { useRouter } from 'vue-router'

  const loginUserStore = useLoginUserStore()
  const { user: loginUser, activeSpaceUid } = storeToRefs(loginUserStore)
  const websocketStore = useWebSocketStore()
  const router = useRouter()
  const { unreadOf } = useUnreadSpaceStore()

  // 正在切往的目标空间 uid：既做防重入，也用来把切换指示只落在被点的那一个头像上
  const pendingSpaceUid = ref<string>()

  const spaces = computed(() => loginUser.value?.spaces ?? [])

  // 跨空间未读实时推送：后端只把 SPACE_UNREAD 事件发给「不在消息空间」的端，
  // 故这里收到的 spaceUid 必然是非当前空间，直接覆盖即可
  // （当前空间角标恒 0，未读由会话列表负责）
  // 空间名称/图标/描述变更（SPACE_UPDATED）也在这里落地：切换器展示的就是空间元数据
  let unsubscribeWs: (() => void) | null = null
  onMounted(() => {
    unsubscribeWs = websocketStore.subscribe((type, data) => {
      if (type !== 'event') return
      const event = data as {
        eventType?: string
        spaceUid?: string
        unread?: number
        name?: string
        avatar?: string
        description?: string
      }
      if (event?.eventType === UserEventTypeEnum.SPACE_UPDATED) {
        if (!event.spaceUid) return
        loginUserStore.updateSpace(event.spaceUid, {
          name: event.name ?? undefined,
          avatar: event.avatar ?? undefined,
          description: event.description ?? undefined,
        })
        return
      }
      if (event?.eventType !== UserEventTypeEnum.SPACE_UNREAD) return
      const spaceUid = event.spaceUid
      const unread = Number(event.unread)
      if (!spaceUid || !Number.isFinite(unread)) return
      useUnreadSpaceStore().set(spaceUid, unread)
    })
  })
  onUnmounted(() => {
    if (unsubscribeWs) {
      unsubscribeWs()
      unsubscribeWs = null
    }
  })

  const handleSwitch = async (spaceUid: string) => {
    if (pendingSpaceUid.value || spaceUid === activeSpaceUid.value) return
    pendingSpaceUid.value = spaceUid
    try {
      await switchTo(spaceUid)
    } finally {
      pendingSpaceUid.value = undefined
    }
  }

  /**
   * 原地切换空间：直接用 store 里的列表，不预取——点的空间只能来自已渲染的列表，
   * 预取加不回任何信息，还多一次失败点。
   * 无效目标由后端 switchSpace 的成员校验拦掉，toast 后留在原空间（不跳登录）；
   * 若当前空间都已被移出，任何带旧头的请求都是 401，照样登出回登录页。有没有预取一个样。
   * 后端把本端 WS 会话翻到新空间（不重连），连接已死时跳过翻转，
   * 下次重连握手会带着新的 activeSpaceUid 落到新空间。
   */
  const switchTo = async (spaceUid: string): Promise<boolean> => {
    if (!spaceUid || spaceUid === activeSpaceUid.value) {
      return true
    }

    try {
      // 后端校验成员资格并把本端 WS 会话翻到新空间，不回 user（信息未变）；
      // 顺带回最新空间列表，直接用它刷新
      const spaces = await loginService.switchSpace(
        spaceUid,
        websocketStore.clientSessionId() ?? undefined
      )

      // applySpaces 内部重置 sessionUids/friendUids；通讯录由 activeSpaceUid watch 触发重拉
      loginUserStore.applySpaces(spaces, spaceUid)
      // 未读角标快照随切换落地（新激活空间置 0）
      useUnreadSpaceStore().applySnapshot(spaces, spaceUid)

      await router.replace('/')
      logService.log('已切换空间: ' + spaceUid)
      return true
    } catch (error: any) {
      logService.error(error, true, '切换空间失败')
      return false
    }
  }
</script>

<style lang="less" scoped>
  .space-strip {
    display: flex;
    align-items: center;
    gap: 6px;
  }

  // 只有一个空间：头像 + 名称，无切换交互
  .space-single {
    display: flex;
    align-items: center;
    gap: 8px;
    min-width: 0;
  }

  .space-single__name {
    font-size: 14px;
    font-weight: 500;
    color: rgb(var(--v-theme-on-surface));
    white-space: nowrap;
    overflow: hidden;
    text-overflow: ellipsis;
    max-width: 160px;
  }

  .space-avatar-btn {
    position: relative;
    display: flex;
    align-items: center;
    justify-content: center;
    width: 32px;
    height: 32px;
    border: 2px solid transparent;
    border-radius: 50%;
    background: transparent;
    cursor: pointer;
    transition:
      border-color 0.15s,
      transform 0.15s;

    &:hover:not(:disabled):not(.space-avatar-btn--active) {
      transform: scale(1.1);
    }

    &:focus {
      outline: none;
    }

    // 切换期间只挡重复点击，不做整体置灰：:disabled 是给整条按钮绑的，
    // 一旦改 opacity 就连当前激活的头像一起变半透明，观感就是"闪一下"。
    // 切换指示改由目标头像上的进度环承担（见 .space-avatar-btn__spinner）。
    &:disabled {
      cursor: default;
    }
  }

  .space-avatar-btn__spinner {
    position: absolute;
    top: 50%;
    left: 50%;
    transform: translate(-50%, -50%);
    pointer-events: none;
  }

  // 未读指示线：头像下方一条短红线，不占布局、不挡点击
  .space-avatar-btn__unread-line {
    position: absolute;
    bottom: -7px;
    left: 50%;
    transform: translateX(-50%);
    width: 28px;
    height: 4px;
    border-radius: 2px;
    // 与消息列 tab 未读色带同调（#ff1744），略降透明度避免刺眼
    background: rgba(255, 23, 68, 0.9);
    pointer-events: none;
  }

  // 高亮环进出都走过渡，避免激活态在头像之间硬跳过去
  .space-avatar {
    transition: box-shadow 0.15s ease;
  }

  .space-avatar--active {
    box-shadow: 0 0 0 2px #fff;
  }
</style>

<style lang="less">
  .space-tooltip {
    background: rgba(0, 0, 0, 0.8) !important;
    color: #fff !important;
    font-size: 12px;
    padding: 4px 10px;
    border-radius: 6px;
    box-shadow: 0 2px 8px rgba(0, 0, 0, 0.25);
  }
</style>
