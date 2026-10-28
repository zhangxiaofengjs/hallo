<template>
  <div class="space-panel ma-3">
    <!-- 查询区 -->
    <v-card rounded="0" elevation="0" class="mb-4 query-card">
      <v-card-text class="px-4 py-5">
        <v-row align="center">
          <v-col cols="12" md="3" class="d-flex">
            <SearchField v-model="keywordInput" placeholder="输入空间名称搜索" />
          </v-col>
          <v-col cols="12" md="6" class="d-flex align-center ga-2">
            <v-btn color="primary" prepend-icon="mdi-plus" @click="addSpace">新增空间</v-btn>
            <v-spacer />
          </v-col>
        </v-row>
      </v-card-text>
    </v-card>

    <!-- 用量告警：有空间达到阈值时，在列表上方置顶提示（单行，尽量不挤占列表高度） -->
    <v-alert
      v-if="quotaWarnings.length"
      type="error"
      variant="tonal"
      density="compact"
      rounded="0"
      :icon="false"
      class="quota-alert mb-2"
    >
      有 {{ quotaWarnings.length }} 个空间用量达到告警阈值：{{ warningNames }}
    </v-alert>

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
          <Avatar size="32" :text="item.name" :avatar="item.avatar" />
        </template>

        <template #item.spaceUid="{ item }">
          <div class="d-flex align-center">
            <span class="uid-text" :title="item.spaceUid">{{ shortUid(item.spaceUid) }}</span>
            <CopyToClipboardButton :value="item.spaceUid" class="ml-1" />
          </div>
        </template>

        <template #item.quotaBytes="{ item }">
          {{ formatFileSize(item.quotaBytes ?? 0) }}
        </template>

        <template #item.usedFileBytes="{ item }">
          {{ formatFileSize(item.usedFileBytes ?? 0) }}
        </template>

        <template #item.usedDbBytes="{ item }">
          {{ formatFileSize(item.usedDbBytes ?? 0) }}
        </template>

        <template #item.usagePercent="{ item }">
          <div class="d-flex align-center ga-1">
            <span>{{ item.usagePercent == null ? '-' : `${item.usagePercent}%` }}</span>
            <v-chip v-if="item.quotaWarning" color="error" size="x-small" variant="flat">
              告警
            </v-chip>
          </div>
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
    <space-edit-dialog v-model="dialogVisible" :space="currentSpace" />
    <input-dialog
      v-model="nameDialogVisible"
      title="新增空间"
      label="空间名称"
      placeholder="请输入空间名称"
      :loading="creating"
      @confirm="handleCreateSpace"
    />
  </div>
</template>

<script setup lang="ts">
  import Avatar from '@/components/Avatar.vue'
  import ConfirmPopover from '@/components/ConfirmPopover.vue'
  import CopyToClipboardButton from '@/components/CopyToClipboardButton.vue'
  import InputDialog from '@/components/InputDialog.vue'
  import SearchField from '@/components/SearchField.vue'
  import { useToast } from '@/composables/useToast'
  import systemSpaceService from '@/services/systemSpaceService'
  import type { AdminSpace } from '@/types/space'
  import type BizError from '@/utils/bizErrorUtil'
  import { formatFileSize } from '@/utils/fileUtil'
  import SpaceEditDialog from '@/views/system/space/SpaceManagePanel/SpaceEditDialog.vue'
  import '@styles/common.less'
  import { computed, onMounted, ref, watch } from 'vue'
  import type { DataTableHeader } from 'vuetify'

  const spaces = ref<AdminSpace[]>([])
  const loading = ref(false)
  const page = ref(1)
  const itemsPerPage = ref(10)
  const keywordInput = ref('')

  const headers: DataTableHeader[] = [
    { title: 'No.', key: 'num', sortable: false, width: 56 },
    { title: '图标', key: 'avatar', sortable: false, width: 64 },
    { title: 'ID', key: 'spaceUid', width: 200 },
    { title: '空间名', key: 'name', maxWidth: 160 },
    { title: '人数', key: 'memberCount', width: 96 },
    { title: '分配空间', key: 'quotaBytes', width: 110 },
    { title: '文件占用', key: 'usedFileBytes', width: 110 },
    { title: '表占用', key: 'usedDbBytes', width: 120 },
    { title: '用量', key: 'usagePercent', width: 110 },
    { title: '状态', key: 'locked', width: 90 },
    { title: '描述', key: 'description', maxWidth: 220, sortable: false },
    { title: '操作', key: 'actions', sortable: false, width: 170 },
  ]

  const toast = useToast()
  const dialogVisible = ref(false)
  const currentSpace = ref<AdminSpace | null>(null)

  // 实时搜索（防抖由 SearchField 负责，400ms）
  watch(keywordInput, () => {
    page.value = 1
    loadSpaces()
  })

  const loadSpaces = async () => {
    loading.value = true
    try {
      spaces.value = await systemSpaceService.getSpaceList(keywordInput.value?.trim() || '')
    } finally {
      loading.value = false
    }
  }

  const shortUid = (uid: string): string =>
    uid && uid.length > 14 ? `${uid.slice(0, 6)}…${uid.slice(-6)}` : uid

  // 用量告警：只提示当前列表里超阈值的空间，编辑配额或搜索后随列表一起刷新
  const quotaWarnings = computed(() => spaces.value.filter((s) => s.quotaWarning))
  const warningNames = computed(() => {
    const names = quotaWarnings.value.map((s) => s.name)
    return names.length > 3 ? `${names.slice(0, 3).join('、')} 等` : names.join('、')
  })

  // 新增空间：先输名称建出来，再打开编辑框继续填
  const nameDialogVisible = ref(false)
  const creating = ref(false)
  const addSpace = () => {
    nameDialogVisible.value = true
  }
  const handleCreateSpace = async (name: string) => {
    creating.value = true
    try {
      const created = await systemSpaceService.addSpace({ name })
      toast.success('新增成功')
      await loadSpaces()
      nameDialogVisible.value = false
      currentSpace.value = spaces.value.find((s) => s.spaceUid === created.spaceUid) ?? created
      dialogVisible.value = true
    } catch (err) {
      const error = err as BizError
      toast.error(error.message)
    } finally {
      creating.value = false
    }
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

  onMounted(() => {
    void loadSpaces()
  })
</script>

<style scoped>
  .query-card {
    min-height: 80px;
    flex-shrink: 0;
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

  /* Vuetify 的 .v-alert 自带 flex: 1 1，放在纵向 flex 容器里会被拉高，这里固定为内容高度 */
  .quota-alert {
    flex: 0 0 auto;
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
