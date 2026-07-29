<template>
  <v-dialog :model-value="modelValue" @update:model-value="emit('update:modelValue', $event)" max-width="770" max-height="90vh" persistent>
    <v-card>
      <v-card-title class="font-weight-bold">{{ dialogTitle }}</v-card-title>
      <v-divider></v-divider>

      <v-card-text class="pb-1">
        <v-text-field
          ref="searchInputRef"
          v-model="searchKeyword"
          label="查找联系人"
          placeholder="输入昵称或邮箱"
          prepend-inner-icon="mdi-magnify"
          variant="outlined"
          density="compact"
          hide-details
          clearable
          single-line
          @click:clear="searchKeyword = ''"
          @focus="handleSearchFocus"
        ></v-text-field>

      </v-card-text>

      <v-divider></v-divider>

      <!-- 用户列表 + 右侧索引条 -->
      <div class="user-list-wrapper position-relative">
        <!-- 列头：全选 + 列名 -->
        <div class="user-list-header d-flex align-center" style="padding-left: 12px; padding-right: 34px;">
          <div class="col-checkbox-avatar d-flex align-center">
            <v-checkbox
              :model-value="selectAll"
              :indeterminate="isIndeterminate"
              hide-details
              density="compact"
              class="mr-1"
              @update:model-value="handleSelectAll"
            ></v-checkbox>
          </div>
          <div class="col-nickname text-body-2 font-weight-bold text-medium-emphasis">姓名</div>
          <div class="col-email text-body-2 font-weight-bold text-medium-emphasis">邮箱</div>
          <div class="col-status text-body-2 font-weight-bold text-medium-emphasis text-right">在线状态</div>
        </div>
        <v-divider></v-divider>

        <div
          ref="listContainerRef"
          class="pt-1 pb-2"
          style="max-height: 45vh; padding-right: 26px; padding-left: 12px; padding-top: 4px; overflow-y: scroll; transition: max-height 0.3s ease;"
        >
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
              :class="['user-row d-flex align-center py-1 cursor-pointer', { 'user-row-selected': isSelected(user) && !isAlreadyAdded(user), 'user-row-added': isAlreadyAdded(user) }]"
              @click="toggleUserSelection(user)"
            >
                  <!-- 列1: checkbox + 头像 -->
                  <div class="col-checkbox-avatar d-flex align-center">
                    <v-checkbox
                      :model-value="isSelected(user)"
                      :disabled="isAlreadyAdded(user)"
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
                      <v-avatar
                        :color="toolService.getAvatarColor(user.uid)"
                        :text="(user.nickname || '?').substring(0, 1)"
                        :image="resolveAvatarUrl(user.avatar)"
                        size="32"
                        class="text-h6"
                      ></v-avatar>
                    </v-badge>
                  </div>
                  <!-- 列2: 姓名 -->
                  <div class="col-nickname text-body-2 text-truncate">{{ user.nickname }}</div>
                  <!-- 列3: 邮箱 + 复制 -->
                  <div class="col-email d-flex align-center">
                    <span class="text-body-2 text-medium-emphasis text-truncate">{{ user.mail }}</span>
                    <v-btn
                      v-if="user.mail"
                      :icon="copiedUid === user.uid ? 'mdi-check' : 'mdi-content-copy'"
                      density="compact"
                      variant="plain"
                      size="x-small"
                      class="ml-1"
                      :color="copiedUid === user.uid ? 'success' : 'grey-lighten-1'"
                      @click.stop="copyEmail(user.mail || '', user.uid, $event)"
                    ></v-btn>
                  </div>
                  <!-- 列4: 在线状态 -->
                  <div class="col-status text-right">
                    <v-chip size="small" label variant="tonal" :color="getStatusChipColor(user)">
                      {{ i8nService.text(user.status!) }}
                    </v-chip>
                  </div>
                </div>
          </template>
          <div v-if="filteredSections.length === 0" class="text-center text-medium-emphasis py-6">
            {{
              searchKeyword
                ? '未找到匹配的联系人'
                : mode === 'forward'
                  ? '暂无可转发的联系人或群组'
                  : '暂无可用联系人'
            }}
          </div>
        </div>

        <!-- 右侧索引条 -->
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

      <v-divider></v-divider>

      <v-card-actions class="py-2 pl-3 pr-2">
        <div class="d-flex align-center ga-4 bottom-filters">
          <v-checkbox
            v-if="mode !== 'forward'"
            v-model="showAddedContacts"
            :label="mode === 'addToGroup' ? '显示已有成员' : '显示已添加联系人'"
            density="compact"
            hide-details
          ></v-checkbox>
          <v-checkbox
            v-model="showOnlineOnly"
            :label="mode === 'forward' ? '仅显示在线' : '仅显示在线用户'"
            density="compact"
            hide-details
          ></v-checkbox>
        </div>
        <v-spacer></v-spacer>
        <v-btn color="grey" variant="flat" size="small" @click="handleCancel">取消</v-btn>
        <v-btn
          color="primary"
          variant="flat"
          size="small"
          :disabled="confirmDisabled"
          @click="handleConfirm"
        >
          {{ confirmButtonText }}
        </v-btn>
      </v-card-actions>
    </v-card>
  </v-dialog>
</template>

<script lang="ts" setup>
import { computed, ref, watch, nextTick } from 'vue'
import type { User } from '@/types/user'
import { UserStatusEnum, UserGroupEnum } from '@/enums/userEnum'
import userService from '@/services/userService'
import toolService from '@/utils/toolUtil'
import { resolveAvatarUrl } from '@/utils/avatarUtil'
import i8nService from '@/utils/i8nUtil'


interface Props {
  modelValue: boolean
  mode?: 'addFriend' | 'forward' | 'addToGroup'
  excludeUids?: string[]
}

const props = withDefaults(defineProps<Props>(), {
  mode: 'addFriend',
  excludeUids: () => [],
})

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
const friendUidSet = ref<Set<string>>(new Set())
const selectedUids = ref<Set<string>>(new Set())
const searchInputRef = ref()
const searchKeyword = ref('')

function handleSearchFocus() {
  nextTick(() => {
    const input = searchInputRef.value?.$el?.querySelector?.('input')
    input?.select()
  })
}
const showAddedContacts = ref(false)
const showOnlineOnly = ref(true)
const selectAll = ref(false)
const copiedUid = ref('')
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

// 加载数据
async function loadData() {
  try {
    if (props.mode === 'forward') {
      const groups = await userService.getLoginUserGroups()
      const friends = groups.find((g) => g.type === UserGroupEnum.FRIEND)?.users || []
      const groupUsers = groups.find((g) => g.type === UserGroupEnum.GROUP)?.users || []
      const excludeSet = new Set(props.excludeUids)
      allUsers.value = [...friends, ...groupUsers].filter((u) => !excludeSet.has(u.uid))
      friendUidSet.value = new Set()
      selectedUids.value = new Set()
      return
    }

    const [users, groups] = await Promise.all([
      userService.getAllUsers(),
      userService.getLoginUserGroups(),
    ])

    // 构建已添加好友 uid 集合
    const friendGroup = groups.find((g) => g.type === UserGroupEnum.FRIEND)
    const uids = new Set<string>()
    if (friendGroup) {
      for (const u of friendGroup.users) {
        uids.add(u.uid)
      }
    }
    friendUidSet.value = uids

    // 数据加载完成后，补设已添加用户为选中状态
    selectedUids.value = new Set(alreadyAddedUids.value)

    // addFriend 模式：永久排除 excludeUids；addToGroup 模式：交给 checkbox 控制
    if (props.mode === 'addToGroup') {
      allUsers.value = users
    } else {
      const excludeSet = new Set(props.excludeUids)
      allUsers.value = users.filter((u) => !excludeSet.has(u.uid))
    }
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
      showAddedContacts.value = props.mode === 'forward'
      selectedUids.value = props.mode === 'forward' ? new Set() : new Set(alreadyAddedUids.value)
      loadData()
    }
  }
)

// 已添加用户的 uid 集合
const alreadyAddedUids = computed(() => {
  if (props.mode === 'forward') {
    return new Set<string>()
  }
  return props.mode === 'addToGroup'
    ? new Set(props.excludeUids)
    : friendUidSet.value
})

// 过滤后的分组数据
interface Section {
  initial: string
  users: User[]
}

const filteredSections = computed<Section[]>(() => {
  const keyword = (searchKeyword.value || '').toLowerCase().trim()

  let filtered = allUsers.value.filter((u) => {
    // 搜索关键词过滤
    if (keyword) {
      const matchNick = u.nickname?.toLowerCase().includes(keyword)
      const matchMail = u.mail?.toLowerCase().includes(keyword)
      if (!matchNick && !matchMail) return false
    }

    // 已添加过滤：addFriend 按好友过滤，addToGroup 按已有群成员过滤
    if (!showAddedContacts.value) {
      if (alreadyAddedUids.value.has(u.uid)) return false
    }

    // 在线过滤
    if (showOnlineOnly.value && u.status !== UserStatusEnum.ONLINE) {
      return false
    }

    return true
  })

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
function isAlreadyAdded(user: User): boolean {
  return alreadyAddedUids.value.has(user.uid)
}

// 切换选中
function toggleUserSelection(user: User) {
  if (isAlreadyAdded(user)) return
  const newSet = new Set(selectedUids.value)
  if (newSet.has(user.uid)) {
    newSet.delete(user.uid)
  } else {
    newSet.add(user.uid)
  }
  selectedUids.value = newSet
  updateSelectAllState()
}

// 全选/取消（已添加用户始终保留）
function handleSelectAll(val: boolean | null) {
  const allFilteredUids = filteredSections.value
    .flatMap((s) => s.users.map((u) => u.uid))
    .filter((uid) => !alreadyAddedUids.value.has(uid))
  if (val) {
    const newSet = new Set(alreadyAddedUids.value)
    allFilteredUids.forEach((uid) => newSet.add(uid))
    selectedUids.value = newSet
    selectAll.value = true
  } else {
    selectedUids.value = new Set(alreadyAddedUids.value)
    selectAll.value = false
  }
}

// 获取当前列表中可选择的 uid（排除已添加用户，因为不可取消勾选）
function getSelectableUids(): string[] {
  return filteredSections.value
    .flatMap((s) => s.users.map((u) => u.uid))
    .filter((uid) => !alreadyAddedUids.value.has(uid))
}

function countSelectedSelectable(): number {
  return getSelectableUids().filter((uid) => selectedUids.value.has(uid)).length
}

const confirmDisabled = computed(() => {
  if (props.mode !== 'forward') return false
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

// 邮箱复制
function copyEmail(mail: string, uid: string, event?: MouseEvent) {
  if (!mail) return
  if (!navigator.clipboard) {
    const textarea = document.createElement('textarea')
    textarea.value = mail
    textarea.setAttribute('readonly', '')
    textarea.style.position = 'fixed'
    textarea.style.left = '-9999px'
    textarea.style.top = '-9999px'

    // 关键：插入到 dialog 内部而非 document.body，避免 Vuetify focus trap 抢走焦点
    const container = (event?.target as HTMLElement)?.closest('.v-card') || document.body
    container.appendChild(textarea)
    textarea.select()

    const ok = document.execCommand('copy')

    textarea.remove()

    if (!ok) {
      console.error('复制失败')
    } else {
      console.info("复制成功")
      copiedUid.value = uid
      setTimeout(() => {
        copiedUid.value = ''
      }, 1200)
    }
    return ok;
  }
  navigator.clipboard.writeText(mail).then(() => {
    copiedUid.value = uid
    setTimeout(() => {
      copiedUid.value = ''
    }, 1200)
  }).catch(() => {})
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
  const visibleUids = new Set(
    filteredSections.value.flatMap((s) => s.users.map((u) => u.uid))
  )
  const selectedUsers = allUsers.value.filter(
    (u) => selectedUids.value.has(u.uid) && !isAlreadyAdded(u) && visibleUids.has(u.uid)
  )
  emit('confirm', selectedUsers)
  emit('update:modelValue', false)
}
</script>

<style lang="less" scoped>
.user-list-wrapper {
  position: relative;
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

  &-added {
    background-color: rgba(var(--v-theme-on-surface), 0.04);

    &:hover {
      background-color: rgba(var(--v-theme-on-surface), 0.06);
    }
  }
}

.index-bar {
  position: absolute;
  right: 11px;
  /* 避开表头区域，贴齐可滚动列表高度 */
  top: 40px;
  bottom: 4px;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: space-between;
  width: 28px;
  z-index: 1;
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
  transition: color 0.15s, background-color 0.15s;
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
</style>
