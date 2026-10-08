<template>
  <div class="space-panel ma-3">
    <!-- 查询区 -->
    <v-card rounded="0" elevation="0" class="mb-4 query-card">
      <v-card-text class="px-4 py-5">
        <v-row align="center">
          <v-col cols="12" md="3" class="d-flex">
            <v-text-field
              v-model="keywordInput"
              placeholder="输入空间名称搜索"
              variant="outlined"
              density="compact"
              hide-details
              clearable
              class="search-input"
              spellcheck="false"
            />
          </v-col>
          <v-col cols="12" md="6" class="d-flex align-center ga-2">
            <v-btn color="primary" prepend-icon="mdi-plus" @click="addSpace">新增空间</v-btn>
            <v-spacer />
          </v-col>
        </v-row>
      </v-card-text>
    </v-card>

    <!-- 空间列表 -->
    <v-card rounded="0" elevation="0" class="table-card">
      <v-card-title class="px-4 py-3 d-flex align-center justify-space-between">
        <span class="text-subtitle-1 font-weight-bold">空间列表</span>
      </v-card-title>

      <v-data-table
        v-model:page="page"
        v-model:items-per-page="itemsPerPage"
        :headers="headers"
        :items="spaces"
        :loading="loading"
        fixed-header
        class="space-table text-body-2 table-hover-blue"
        sort-asc-icon="mdi-sort-ascending"
        sort-desc-icon="mdi-sort-descending"
        sort-icon="mdi-swap-vertical"
        loading-text="加载中..."
        no-data-text="暂无数据"
        items-per-page-text="每页条数"
        page-text="{0} - {1} 共 {2} 条"
        striped="even"
        hover
      >
        <template #item.num="{ index }">
          {{ (page - 1) * itemsPerPage + index + 1 }}
        </template>

        <template #item.avatar="{ item }">
          <v-avatar size="32" :image="resolveAvatarUrl(item.avatar)" color="primary">
            <span v-if="!resolveAvatarUrl(item.avatar)">{{ avatarFallback(item.name) }}</span>
          </v-avatar>
        </template>

        <template #item.spaceUid="{ item }">
          <span
            class="uid-text"
            :title="`${item.spaceUid}（点击复制）`"
            @click="copyUid(item.spaceUid)"
          >
            {{ shortUid(item.spaceUid) }}
          </span>
        </template>

        <template #item.quotaBytes="{ item }">
          {{ formatQuota(item) }}
        </template>

        <template #item.usedFileBytes="{ item }">
          {{ formatFileSize(item.usedFileBytes ?? 0) }}
        </template>

        <template #item.usedDbBytes="{ item }">
          {{ formatFileSize(item.usedDbBytes ?? 0) }}
        </template>

        <template #item.locked="{ item }">
          <v-chip
            size="small"
            label
            variant="tonal"
            :color="item.locked ? 'error' : 'success'"
            style="user-select: none"
          >
            {{ item.locked ? '锁定' : '正常' }}
          </v-chip>
        </template>

        <template #item.description="{ item }">
          <span class="desc-text" :title="item.description">{{ item.description || '-' }}</span>
        </template>

        <template #item.actions="{ item }">
          <div style="white-space: nowrap">
            <v-btn color="primary" size="small" variant="tonal" @click="editSpace(item)">
              编辑
            </v-btn>
            <ConfirmPopover
              :title="item.locked ? '解锁空间' : '锁定空间'"
              :message="
                item.locked
                  ? `确认解锁空间「${item.name}」吗？解锁后成员可重新切入。`
                  : `确认锁定空间「${item.name}」吗？锁定后该空间访问，但是存量数据会保留。`
              "
              :confirm-text="item.locked ? '解锁' : '锁定'"
              @confirm="toggleLock(item)"
            >
              <template #activator>
                <v-btn
                  class="ml-2"
                  :color="item.locked ? 'success' : 'warning'"
                  size="small"
                  variant="tonal"
                >
                  {{ item.locked ? '解锁' : '锁定' }}
                </v-btn>
              </template>
            </ConfirmPopover>
          </div>
        </template>
      </v-data-table>
    </v-card>
    <space-edit-dialog
      v-model="dialogVisible"
      :space="currentSpace"
      :default-quota-bytes="defaultQuotaBytes"
      @success="handleDialogSuccess"
    />
  </div>
</template>

<script setup lang="ts">
  import ConfirmPopover from '@/components/ConfirmPopover.vue'
  import { useToast } from '@/composables/useToast'
  import systemConfigService from '@/services/systemConfigService'
  import systemSpaceService from '@/services/systemSpaceService'
  import type { AdminSpace } from '@/types/space'
  import { resolveAvatarUrl } from '@/utils/avatarUtil'
  import type BizError from '@/utils/bizErrorUtil'
  import { formatFileSize } from '@/utils/fileUtil'
  import SpaceEditDialog from '@/views/system/space/SpaceManagePanel/SpaceEditDialog.vue'
  import '@styles/common.less'
  import { onMounted, ref, watch } from 'vue'
  import type { DataTableHeader } from 'vuetify'

  const spaces = ref<AdminSpace[]>([])
  const loading = ref(false)
  const page = ref(1)
  const itemsPerPage = ref(10)
  const keywordInput = ref('')
  const defaultQuotaBytes = ref<number>(10 * 1024 * 1024 * 1024)

  const headers: DataTableHeader[] = [
    { title: 'No.', key: 'num', sortable: false, width: 56 },
    { title: '图标', key: 'avatar', sortable: false, width: 64 },
    { title: 'UUID', key: 'spaceUid', width: 200 },
    { title: '空间名', key: 'name', maxWidth: 160 },
    { title: '人数', key: 'memberCount', width: 96 },
    { title: '分配空间', key: 'quotaBytes', width: 110 },
    { title: '文件占用', key: 'usedFileBytes', width: 110 },
    { title: '表占用', key: 'usedDbBytes', width: 120 },
    { title: '状态', key: 'locked', width: 90 },
    { title: '描述', key: 'description', maxWidth: 220, sortable: false },
    { title: '操作', key: 'actions', sortable: false, width: 170 },
  ]

  const toast = useToast()
  const dialogVisible = ref(false)
  const currentSpace = ref<AdminSpace | null>(null)

  // 实时搜索（防抖 400ms）
  let searchTimer: ReturnType<typeof setTimeout> | null = null
  watch(keywordInput, () => {
    if (searchTimer) clearTimeout(searchTimer)
    searchTimer = setTimeout(() => {
      page.value = 1
      loadSpaces()
    }, 400)
  })

  const loadSpaces = async () => {
    loading.value = true
    try {
      spaces.value = await systemSpaceService.getSpaceList(keywordInput.value?.trim() || '')
    } finally {
      loading.value = false
    }
  }

  const loadDefaultQuota = async () => {
    try {
      defaultQuotaBytes.value = await systemConfigService.getSpaceDefaultQuotaBytes()
    } catch {
      // 取不到则用 10GB 兜底展示
    }
  }

  const formatQuota = (item: AdminSpace): string => {
    const bytes = item.quotaBytes ?? defaultQuotaBytes.value
    return formatFileSize(bytes ?? 0)
  }

  const avatarFallback = (name?: string): string => (name || '?').slice(0, 1)

  const shortUid = (uid: string): string =>
    uid && uid.length > 14 ? `${uid.slice(0, 6)}…${uid.slice(-6)}` : uid

  const copyUid = async (uid: string) => {
    try {
      await navigator.clipboard.writeText(uid)
      toast.success('UUID 已复制')
    } catch {
      toast.error('复制失败')
    }
  }

  // 新增空间
  const addSpace = () => {
    currentSpace.value = null
    dialogVisible.value = true
  }
  // 编辑空间
  const editSpace = (space: AdminSpace) => {
    currentSpace.value = space
    dialogVisible.value = true
  }

  // 锁定 / 解锁（行内气泡确认）
  const toggleLock = async (space: AdminSpace) => {
    try {
      await systemSpaceService.updateSpace({
        spaceUid: space.spaceUid,
        locked: !space.locked,
      })
      toast.success(space.locked ? '解锁成功' : '锁定成功')
      await loadSpaces()
    } catch (err) {
      const error = err as BizError
      toast.error(error.message)
    }
  }

  const handleDialogSuccess = async () => {
    await loadSpaces()
  }

  onMounted(() => {
    void loadDefaultQuota()
    void loadSpaces()
  })
</script>

<style scoped>
  .query-card {
    min-height: 80px;
    flex-shrink: 0;
  }

  .search-input :deep(.v-field__outline) {
    --v-field-border-opacity: 1;
    color: #d9d9d9;
  }

  .space-panel {
    display: flex;
    flex-direction: column;
    height: calc(100% - 24px);
    min-height: 0;
  }

  .table-card {
    flex: 1;
    min-height: 0;
    display: flex;
    flex-direction: column;
  }

  .space-table {
    flex: 1;
    min-height: 0;
    display: flex;
    flex-direction: column;
  }
  .space-table :deep(.v-table) {
    flex: 1;
    min-height: 0;
    display: flex;
    flex-direction: column;
  }
  .space-table :deep(.v-table__wrapper) {
    flex: 1;
    min-height: 0;
    overflow-y: auto;
  }

  .uid-text {
    font-family: monospace;
    font-size: 12px;
    cursor: pointer;
    color: rgb(var(--v-theme-primary));
  }

  .desc-text {
    display: inline-block;
    max-width: 200px;
    overflow: hidden;
    text-overflow: ellipsis;
    white-space: nowrap;
    vertical-align: middle;
  }
</style>
