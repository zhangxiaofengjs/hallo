<!--
  UserSelectDialog — 用户多选弹窗：传入候选用户一览，顶部按关键词过滤，
  勾选后确定返回所选用户数组。

  过滤逻辑：
  - 默认（remote=false）：仅按关键词过滤传入的 users；候选范围（哪些用户可选）由调用方决定。
  - 远程（remote=true）：不做本地过滤，users 即已过滤的结果；打开时与关键词变化时
    通过 search 事件交给调用方去后端查询（配套 loading 展示加载态）。

  Props:
    modelValue  可见性（v-model）
    users       候选用户一览
    title       标题文字，默认「选择成员」
    remote      是否远程搜索（本地不过滤），默认 false
    loading     远程搜索加载态，默认 false
    single      单选模式（点选替换选择，默认多选），默认 false

  Events:
    update:modelValue  可见性
    confirm            确定，载荷为所选用户数组
    search             远程模式下的关键词（打开时为空串），仅在 remote=true 时触发

  用法:
    <UserSelectDialog v-model="visible" :users="candidates" @confirm="handleConfirm" />
    <UserSelectDialog v-model="visible" :users="candidates" remote :loading="loading"
      @search="fetch" @confirm="handleConfirm" />
-->
<template>
  <Dialog
    v-model="visible"
    :title="title"
    :max-width="420"
    :confirm-disabled="selectedUids.length === 0"
    persistent
    @confirm="handleConfirm"
  >
    <v-card-text class="pt-2 pb-2">
      <SearchField v-model="searchKeyword" label="查找成员" placeholder="输入姓名或账户" />
      <v-divider class="mt-2" />
      <div class="overflow-y-auto h-scrollbar" style="height: 336px">
        <div v-if="loading" class="text-center text-medium-emphasis py-4" style="font-size: 15px">
          加载中...
        </div>
        <template v-else>
          <div
            v-if="filteredUsers.length === 0"
            class="text-center text-medium-emphasis py-4"
            style="font-size: 15px"
          >
            无可选成员
          </div>
          <div
            v-for="user in filteredUsers"
            :key="user.uid"
            :class="[
              'user-row d-flex align-center py-1 px-2 cursor-pointer',
              { 'user-row-selected': isSelected(user.uid) },
            ]"
            @click="toggleSelect(user.uid)"
          >
            <v-checkbox
              :model-value="isSelected(user.uid)"
              hide-details
              density="compact"
              class="mr-1"
              @click.stop
              @update:model-value="() => toggleSelect(user.uid)"
            />
            <v-badge
              dot
              :color="toolService.getStatusColor(user)"
              location="bottom right"
              offset-x="-4"
              offset-y="0"
            >
              <Avatar :text="user.nickname" :avatar="user.avatar" size="32" class="text-h6" />
            </v-badge>
            <div class="ml-2">
              <div class="text-truncate" style="font-size: 15px">{{ user.nickname }}</div>
              <div v-if="user.account" class="text-caption text-medium-emphasis">
                @{{ user.account }}
              </div>
            </div>
          </div>
        </template>
      </div>
    </v-card-text>

    <template #actions>
      <v-divider />
      <v-card-actions class="py-2 pr-2">
        <v-spacer />
        <v-btn color="grey" variant="flat" size="small" @click="visible = false">取消</v-btn>
        <v-btn
          color="primary"
          variant="flat"
          size="small"
          :disabled="selectedUids.length === 0"
          @click="handleConfirm"
        >
          确定
        </v-btn>
      </v-card-actions>
    </template>
  </Dialog>
</template>

<script lang="ts" setup>
  import Avatar from '@/components/Avatar.vue'
  import Dialog from '@/components/Dialog.vue'
  import SearchField from '@/components/SearchField.vue'
  import type { User } from '@/types/user'
  import toolService from '@/utils/toolUtil'
  import { computed, ref, watch } from 'vue'

  const props = withDefaults(
    defineProps<{
      modelValue: boolean
      users: User[]
      title?: string
      /** 远程搜索模式：本地不过滤，关键词经 search 事件交给调用方查询 */
      remote?: boolean
      /** 远程搜索加载态 */
      loading?: boolean
      /** 单选模式：点选替换选择（默认多选） */
      single?: boolean
    }>(),
    {
      title: '选择成员',
      remote: false,
      loading: false,
      single: false,
    }
  )

  const emit = defineEmits<{
    'update:modelValue': [value: boolean]
    confirm: [users: User[]]
    search: [keyword: string]
  }>()

  const visible = computed({
    get: () => props.modelValue,
    set: (val: boolean) => emit('update:modelValue', val),
  })

  const searchKeyword = ref('')
  const selectedUids = ref<string[]>([])

  // 每次打开：重置搜索与选择；远程模式下触发一次初始查询
  watch(visible, (val) => {
    if (!val) return
    selectedUids.value = []
    if (props.remote) {
      if (searchKeyword.value !== '') {
        // 值变化会触发下方 keyword watcher 发出 search('')
        searchKeyword.value = ''
      } else {
        emit('search', '')
      }
    } else {
      searchKeyword.value = ''
    }
  })

  // 远程模式：关键词变化交给调用方查询
  watch(searchKeyword, (keyword) => {
    if (props.remote) emit('search', keyword)
  })

  const filteredUsers = computed(() => {
    if (props.remote) return props.users
    const keyword = searchKeyword.value.toLowerCase()
    if (!keyword) return props.users
    return props.users.filter(
      (u) =>
        u.nickname?.toLowerCase().includes(keyword) || u.account?.toLowerCase().includes(keyword)
    )
  })

  const isSelected = (uid: string) => selectedUids.value.includes(uid)

  const toggleSelect = (uid: string) => {
    if (props.single) {
      selectedUids.value = selectedUids.value.includes(uid) ? [] : [uid]
      return
    }
    const idx = selectedUids.value.indexOf(uid)
    if (idx === -1) selectedUids.value.push(uid)
    else selectedUids.value.splice(idx, 1)
  }

  const handleConfirm = () => {
    const selected = selectedUids.value
      .map((uid) => props.users.find((u) => u.uid === uid))
      .filter((u): u is User => !!u)
    if (selected.length === 0) return
    emit('confirm', selected)
    visible.value = false
  }
</script>

<style scoped>
  .user-row {
    border-radius: 6px;
    transition: background-color 0.15s ease;
  }

  .user-row:hover {
    background-color: rgba(var(--v-theme-on-surface), 0.04);
  }

  .user-row-selected {
    background-color: rgba(var(--v-theme-primary), 0.08);
  }

  .user-row-selected:hover {
    background-color: rgba(var(--v-theme-primary), 0.12);
  }
</style>
