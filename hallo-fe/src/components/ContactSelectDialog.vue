<template>
  <Dialog
    :model-value="modelValue"
    @update:model-value="emit('update:modelValue', $event)"
    :title="dialogTitle"
    :max-width="770"
    :max-height="'90vh'"
    persistent
    :show-close="false"
    :confirm-disabled="confirmDisabled"
    @confirm="handleConfirm"
  >
    <v-card-text class="py-2 dialog-card-text">
      <SearchField v-model="searchKeyword" label="查找用户" placeholder="输入姓名、账户或邮箱" />
    </v-card-text>

    <v-divider class="dialog-divider"></v-divider>

    <!-- 用户列表 + 右侧索引条 -->
    <div class="user-list-wrapper position-relative">
      <!-- 列头：全选 + 列名 -->
      <div class="user-list-header d-flex align-center dialog-header-row">
        <div class="col-checkbox-avatar d-flex align-center">
          <v-checkbox
            :model-value="selectAll"
            :indeterminate="isIndeterminate"
            color="primary"
            hide-details
            density="compact"
            class="mr-1"
            @update:model-value="handleSelectAll"
          ></v-checkbox>
        </div>
        <div class="col-nickname text-body-2 font-weight-bold text-medium-emphasis">姓名</div>
        <div class="col-email text-body-2 font-weight-bold text-medium-emphasis">邮箱</div>
        <div class="col-status text-body-2 font-weight-bold text-medium-emphasis text-right">
          在线状态
        </div>
      </div>
      <v-divider class="dialog-divider"></v-divider>

      <div class="list-outer d-flex dialog-list-outer">
        <div ref="listContainerRef" class="pt-1 pb-2 flex-grow-1 h-scrollbar list-scroll-container">
          <template v-for="section in filteredSections" :key="section.initial">
            <div
              :ref="(el: any) => setSectionRef(section.initial, el)"
              class="text-caption font-weight-bold text-medium-emphasis pt-2 pb-1 pl-3"
            >
              {{ section.initial }}
            </div>
            <v-divider class="section-divider"></v-divider>
            <div
              v-for="user in section.users"
              :key="user.uid"
              :class="[
                'user-row d-flex align-center py-1 cursor-pointer',
                { 'user-row-selected': isSelected(user) },
              ]"
              @click="toggleUserSelection(user)"
            >
              <!-- 列1: checkbox + 头像 -->
              <div class="col-checkbox-avatar d-flex align-center">
                <v-checkbox
                  :model-value="isSelected(user)"
                  color="primary"
                  hide-details
                  density="compact"
                  class="mr-1"
                  @click.stop="toggleUserSelection(user)"
                ></v-checkbox>
                <v-badge
                  dot
                  :color="toolService.getStatusColor(user)"
                  location="bottom right"
                  offset-x="-4"
                  offset-y="0"
                >
                  <Avatar :text="user.nickname" :avatar="user.avatar" size="32" class="text-h6" />
                </v-badge>
              </div>
              <!-- 列2: 姓名 + 账号 -->
              <div class="col-nickname">
                <div class="text-body-2 text-truncate nickname-line">{{ user.nickname }}</div>
                <div
                  v-if="user.type !== UserEnum.GROUP && user.account"
                  class="text-caption text-disabled text-truncate account-line"
                >
                  @{{ user.account }}
                </div>
              </div>
              <!-- 列3: 邮箱 + 复制 -->
              <div class="col-email d-flex align-center">
                <span class="text-body-2 text-medium-emphasis text-truncate">{{ user.mail }}</span>
                <CopyToClipboardButton v-if="user.mail" :value="user.mail || ''" class="ml-1" />
              </div>
              <!-- 列4: 在线状态 -->
              <div class="col-status text-right">
                <v-chip size="small" label variant="tonal" :color="getStatusChipColor(user)">
                  {{ USER_STATUS_MAP[user.status!]?.label }}
                </v-chip>
              </div>
            </div>
          </template>
          <div v-if="filteredSections.length === 0" class="text-center text-medium-emphasis py-6">
            无符合条件的用户
          </div>
        </div>

        <!-- 索引条（滚动条左侧，锚定在 list-outer 上不随列表滚动） -->
        <div class="index-bar" v-if="indexItems.length > 0">
          <span
            v-for="item in indexItems"
            :key="item"
            class="index-item"
            :class="{ active: activeIndex === item }"
            :style="indexItemStyle"
            @click="scrollToSection(item)"
          >
            {{ item }}
          </span>
        </div>
      </div>
    </div>

    <template #actions>
      <v-divider />
      <v-card-actions class="py-2 pr-2 dialog-card-actions">
        <div class="d-flex align-center ga-4 bottom-filters">
          <v-checkbox
            v-model="showOnlineOnly"
            :label="'仅显示在线'"
            color="primary"
            density="compact"
            hide-details
          ></v-checkbox>
        </div>
        <v-spacer />
        <v-btn color="grey" variant="flat" size="small" @click="handleCancel">取消</v-btn>
        <v-btn
          color="primary"
          variant="flat"
          size="small"
          :disabled="confirmDisabled"
          class="confirm-btn"
          @click="handleConfirm"
        >
          {{ confirmButtonText }}
        </v-btn>
      </v-card-actions>
    </template>
  </Dialog>
</template>

<script lang="ts" setup>
  import Avatar from '@/components/Avatar.vue'
  import CopyToClipboardButton from '@/components/CopyToClipboardButton.vue'
  import Dialog from '@/components/Dialog.vue'
  import SearchField from '@/components/SearchField.vue'
  import { USER_STATUS_MAP } from '@/constants/userConstant'
  import { UserEventTypeEnum } from '@/enums/eventTypeEnum'
  import { UserEnum, UserGroupEnum, UserStatusEnum } from '@/enums/userEnum'
  import userService from '@/services/userService'
  import { useUsersStore } from '@/stores/usersStore'
  import { useWebSocketStore } from '@/stores/websocketStore'
  import type { User } from '@/types/user'
  import toolService from '@/utils/toolUtil'
  import { computed, onUnmounted, ref, watch } from 'vue'

  // TODO  关于这个mode想要删掉，应该传需要显示的，不能显示的之类过来
  interface Props {
    modelValue: boolean
    mode?: 'addFriend' | 'forward' | 'addToGroup'
    excludeUids?: string[]
  }

  const props = withDefaults(defineProps<Props>(), {
    mode: 'addFriend',
    excludeUids: () => [],
  })

  const websocketStore = useWebSocketStore()
  const usersStore = useUsersStore()
  let unsubscribeStatusEvent: (() => void) | null = null

  function subscribeStatusEvents() {
    unsubscribeStatusEvent?.()
    unsubscribeStatusEvent = websocketStore.subscribe((type, data) => {
      if (type !== 'event') return
      // 转发列表来自名录，在线状态由 store 统一维护，不再改本地副本
      if (props.mode === 'forward') return
      const event = data as { eventType?: string; userUid?: string } | undefined
      if (
        event?.eventType !== UserEventTypeEnum.USER_ONLINE &&
        event?.eventType !== UserEventTypeEnum.USER_OFFLINE
      ) {
        return
      }
      const target = allUsers.value.find((u) => u.uid === event.userUid)
      if (!target) return
      target.status =
        event.eventType === UserEventTypeEnum.USER_ONLINE
          ? UserStatusEnum.ONLINE
          : UserStatusEnum.OFFLINE
    })
  }

  function unsubscribeStatusEvents() {
    unsubscribeStatusEvent?.()
    unsubscribeStatusEvent = null
  }

  onUnmounted(() => unsubscribeStatusEvents())

  const emit = defineEmits<{
    'update:modelValue': [value: boolean]
    confirm: [users: User[]]
  }>()

  const dialogTitle = computed(() => {
    if (props.mode === 'addToGroup') return '添加成员'
    if (props.mode === 'forward') return '转发给'
    return '联系人一览'
  })

  const confirmButtonText = computed(() => (props.mode === 'forward' ? '转发' : '确定'))

  // 状态
  const allUsers = ref<User[]>([])
  // 好友集合来自名录：联系人变化时自动更新，无需弹窗再拉一次
  const friendUidSet = computed(
    () =>
      new Set(
        (usersStore.contactGroups.find((g) => g.type === UserGroupEnum.FRIEND)?.users ?? []).map(
          (u) => u.uid
        )
      )
  )
  const selectedUids = ref<Set<string>>(new Set())
  const searchKeyword = ref('')

  const showOnlineOnly = ref(true)
  const selectAll = ref(false)
  const listContainerRef = ref<HTMLElement | null>(null)

  // 索引条
  const indexItems = computed(() => {
    const initials = new Set<string>()
    for (const section of filteredSections.value) {
      initials.add(section.initial)
    }
    return Array.from(initials)
  })

  const activeIndex = ref('')

  const indexItemStyle = computed(() => {
    const count = indexItems.value.length
    if (count <= 18) return {}
    if (count <= 28) return { fontSize: '11px' }
    if (count <= 40) return { fontSize: '10px' }
    return { fontSize: '9px' }
  })

  // 分段引用映射
  const sectionRefs = ref<Record<string, HTMLElement>>({})

  function setSectionRef(initial: string, el: any) {
    if (!el) {
      delete sectionRefs.value[initial]
      return
    }
    sectionRefs.value[initial] = el instanceof HTMLElement ? el : el.$el || el
  }

  /** 解析索引字母：优先后端 nicknameInitial，否则取昵称首字母 */
  function resolveInitial(user: User): string {
    const fromApi = user.nicknameInitial?.trim()
    if (fromApi) return fromApi.toUpperCase()

    const name = user.nickname?.trim()
    if (!name) return '#'

    const ch = name.charAt(0)
    if (/[a-zA-Z]/.test(ch)) return ch.toUpperCase()
    // 中文等无拼音字段时归入 #
    return '#'
  }

  // 转发候选：好友 + 群，直接取自名录，联系人/在线状态变化时自动更新
  const forwardUsers = computed(() => {
    const groups = usersStore.contactGroups
    const friends = groups.find((g) => g.type === UserGroupEnum.FRIEND)?.users ?? []
    const groupUsers = groups.find((g) => g.type === UserGroupEnum.GROUP)?.users ?? []
    const excludeSet = new Set(props.excludeUids)
    return [...friends, ...groupUsers].filter((u) => !excludeSet.has(u.uid))
  })

  // 加载数据
  async function loadData() {
    try {
      if (props.mode === 'forward') {
        // 候选人由 forwardUsers 实时派生，这里只重置选择态
        selectedUids.value = new Set()
        return
      }

      if (props.mode === 'addToGroup') {
        // 添加群成员：候选为当前空间内的全部用户（不限好友）
        // 已是群成员的用户由 excludeUids / alreadyAddedUids 在列表过滤中排除
        allUsers.value = await userService.getAllUsers()
        selectedUids.value = new Set()
        return
      }

      const users = await userService.getAllUsers()

      // 数据加载完成后，补设已添加用户为选中状态
      selectedUids.value = new Set(alreadyAddedUids.value)

      // addFriend 模式：永久排除 excludeUids
      const excludeSet = new Set(props.excludeUids)
      allUsers.value = users.filter((u) => !excludeSet.has(u.uid))
    } catch (error: any) {
      console.error('加载联系人失败', error)
    }
  }

  // 监听 dialog 打开
  watch(
    () => props.modelValue,
    (val) => {
      if (val) {
        searchKeyword.value = ''
        selectAll.value = false
        sectionRefs.value = {}
        // 转发默认显示全部（含离线）；其他模式保持仅在线
        showOnlineOnly.value = props.mode !== 'forward'
        selectedUids.value = props.mode === 'forward' ? new Set() : new Set(alreadyAddedUids.value)
        loadData()
        subscribeStatusEvents()
      } else {
        unsubscribeStatusEvents()
      }
    },
    { immediate: true }
  )

  // 已添加用户的 uid 集合
  const alreadyAddedUids = computed(() => {
    if (props.mode === 'forward') {
      return new Set<string>()
    }
    return props.mode === 'addToGroup' ? new Set(props.excludeUids) : friendUidSet.value
  })

  // 过滤后的分组数据
  interface Section {
    initial: string
    users: User[]
  }

  const filteredSections = computed<Section[]>(() => {
    const keyword = (searchKeyword.value || '').toLowerCase().trim()

    const filtered = (props.mode === 'forward' ? forwardUsers.value : allUsers.value).filter(
      (u) => {
        // 搜索关键词过滤
        if (keyword) {
          const matchNick = u.nickname?.toLowerCase().includes(keyword)
          const matchAccount = u.account?.toLowerCase().includes(keyword)
          const matchMail = u.mail?.toLowerCase().includes(keyword)
          if (!matchNick && !matchAccount && !matchMail) return false
        }

        // forward 模式不排除，其他模式排除已添加/已有成员
        if (props.mode !== 'forward') {
          if (alreadyAddedUids.value.has(u.uid)) return false
        }

        // 在线过滤
        if (showOnlineOnly.value && u.status !== UserStatusEnum.ONLINE) {
          return false
        }

        return true
      }
    )

    // 按首字母分组
    const sectionMap = new Map<string, User[]>()
    for (const user of filtered) {
      const initial = resolveInitial(user)
      if (!sectionMap.has(initial)) {
        sectionMap.set(initial, [])
      }
      sectionMap.get(initial)!.push(user)
    }

    // 组内按 nicknameKey / 昵称排序（与后端联系人一览一致）
    for (const users of sectionMap.values()) {
      users.sort((a, b) => {
        const ka = (a.nicknameKey || a.nickname || '').toLowerCase()
        const kb = (b.nicknameKey || b.nickname || '').toLowerCase()
        if (ka !== kb) return ka.localeCompare(kb, 'en')
        return (a.nickname || '').localeCompare(b.nickname || '', 'zh')
      })
    }

    // 分组顺序：A-Z → 假名 → #（与 UserMapper ORDER BY 一致）
    const sections: Section[] = []
    const orderOf = (initial: string) => {
      if (initial >= 'A' && initial <= 'Z') return 1
      if (initial === '#') return 3
      if (!initial) return 4
      return 2 // 假名等
    }

    const sortedKeys = Array.from(sectionMap.keys()).sort((a, b) => {
      const oa = orderOf(a)
      const ob = orderOf(b)
      if (oa !== ob) return oa - ob
      return a.localeCompare(b, 'ja')
    })

    for (const key of sortedKeys) {
      sections.push({ initial: key, users: sectionMap.get(key)! })
    }

    return sections
  })

  // 过滤条件变化时重新计算全选状态（selectAll 是 ref，不会自动响应过滤变化）
  watch(filteredSections, () => {
    updateSelectAllState()
  })

  // 判断是否已选中
  function isSelected(user: User): boolean {
    return selectedUids.value.has(user.uid)
  }

  // 判断是否为已添加用户（不可取消勾选）
  // 切换选中
  function toggleUserSelection(user: User) {
    const newSet = new Set(selectedUids.value)
    if (newSet.has(user.uid)) {
      newSet.delete(user.uid)
    } else {
      newSet.add(user.uid)
    }
    selectedUids.value = newSet
    updateSelectAllState()
  }

  // 全选/取消
  function handleSelectAll(val: boolean | null) {
    const allFilteredUids = filteredSections.value.flatMap((s) => s.users.map((u) => u.uid))
    if (val) {
      const newSet = new Set(allFilteredUids)
      selectedUids.value = newSet
      selectAll.value = true
    } else {
      selectedUids.value = new Set()
      selectAll.value = false
    }
  }

  // 获取当前列表中可选择的 uid
  function getSelectableUids(): string[] {
    return filteredSections.value.flatMap((s) => s.users.map((u) => u.uid))
  }

  function countSelectedSelectable(): number {
    return getSelectableUids().filter((uid) => selectedUids.value.has(uid)).length
  }

  const confirmDisabled = computed(() => {
    return countSelectedSelectable() === 0
  })

  // 计算全选状态
  const isIndeterminate = computed(() => {
    const totalCount = getSelectableUids().length
    const selectedCount = countSelectedSelectable()
    return selectedCount > 0 && selectedCount < totalCount
  })

  function updateSelectAllState() {
    const totalCount = getSelectableUids().length
    const selectedCount = countSelectedSelectable()
    if (totalCount === 0) {
      selectAll.value = false
    } else if (selectedCount >= totalCount) {
      selectAll.value = true
    } else {
      selectAll.value = false
    }
  }

  // 状态标签颜色
  function getStatusChipColor(user: User): string {
    switch (user.status) {
      case UserStatusEnum.ONLINE:
        return 'success'
      case UserStatusEnum.AWAY:
        return 'warning'
      case UserStatusEnum.BUSY:
        return 'error'
      default:
        return 'grey'
    }
  }

  // 滚动到分组（在列表容器内滚动，避免 Dialog 内 scrollIntoView 失效）
  function scrollToSection(initial: string) {
    activeIndex.value = initial
    const el = sectionRefs.value[initial]
    const container = listContainerRef.value
    if (el && container) {
      const elTop = el.getBoundingClientRect().top
      const containerTop = container.getBoundingClientRect().top
      const nextTop = container.scrollTop + (elTop - containerTop)
      container.scrollTo({
        top: Math.max(0, nextTop),
        behavior: 'smooth',
      })
    }
    window.setTimeout(() => {
      activeIndex.value = ''
    }, 1500)
  }

  // 按钮操作
  function handleCancel() {
    emit('update:modelValue', false)
  }

  function handleConfirm() {
    const visibleUids = new Set(filteredSections.value.flatMap((s) => s.users.map((u) => u.uid)))
    const source = props.mode === 'forward' ? forwardUsers.value : allUsers.value
    const selectedUsers = source.filter(
      (u) => selectedUids.value.has(u.uid) && visibleUids.has(u.uid)
    )
    emit('confirm', selectedUsers)
    emit('update:modelValue', false)
  }
</script>

<style lang="less" scoped>
  .user-list-wrapper {
    position: relative;
  }

  .dialog-card-text {
    padding-left: 16px;
    padding-right: 16px;
  }

  .dialog-divider {
    margin-left: 16px;
    margin-right: 16px;
  }

  .dialog-header-row {
    margin-left: 16px;
    margin-right: 16px;
    padding-left: 0;
    padding-right: 32px;
  }

  .dialog-list-outer {
    position: relative;
    padding-left: 16px;
    padding-right: 16px;
  }

  .list-scroll-container {
    max-height: 45vh;
    padding-top: 4px;
    padding-right: 22px;
    overflow-y: scroll;
    transition: max-height 0.3s ease;
  }

  .dialog-card-actions {
    padding-left: 16px;
  }

  .user-list-header {
    background-color: rgba(var(--v-theme-on-surface), 0.03);
  }

  .col-checkbox-avatar {
    width: 80px;
    flex-shrink: 0;
  }

  .col-nickname {
    width: 200px;
    flex-shrink: 0;
  }

  .nickname-line {
    line-height: 1.3;
  }

  .account-line {
    line-height: 1.2;
    margin-top: -1px;
  }

  .col-email {
    flex: 1;
    min-width: 0;
    overflow: hidden;
  }

  .section-divider {
    opacity: 0.18;
  }

  .col-status {
    width: 72px;
    flex-shrink: 0;
    padding-right: 8px;
  }

  .bottom-filters :deep(.v-label) {
    font-size: 12px;
  }

  .user-row {
    transition: background-color 0.15s ease;

    &:hover {
      background-color: rgba(var(--v-theme-on-surface), 0.04);
    }

    &-selected {
      background-color: rgba(var(--v-theme-primary), 0.08);

      &:hover {
        background-color: rgba(var(--v-theme-primary), 0.12);
      }
    }
  }

  .index-bar {
    position: absolute;
    top: 0;
    bottom: 0;
    right: 26px;
    display: flex;
    flex-direction: column;
    align-items: center;
    justify-content: space-between;
    width: 22px;
    overflow: hidden;
    pointer-events: none;
  }

  .index-item {
    flex: 1 1 0;
    min-height: 0;
    display: flex;
    align-items: center;
    justify-content: center;
    width: 100%;
    font-size: 12px;
    line-height: 1;
    color: rgba(var(--v-theme-on-surface), 0.55);
    cursor: pointer;
    padding: 0;
    border-radius: 4px;
    transition:
      color 0.15s,
      background-color 0.15s;
    user-select: none;
    pointer-events: auto;

    &:hover {
      color: rgba(var(--v-theme-primary), 1);
      background-color: rgba(var(--v-theme-primary), 0.08);
    }

    &.active {
      color: rgba(var(--v-theme-primary), 1);
      font-weight: bold;
    }
  }

  .confirm-btn[disabled] {
    cursor: not-allowed !important;
    opacity: 0.5 !important;
    pointer-events: auto !important;
  }
</style>
