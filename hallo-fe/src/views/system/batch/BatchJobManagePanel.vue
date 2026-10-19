<template>
  <div class="batch-panel ma-3">
    <v-card rounded="0" elevation="0" class="mb-4">
      <v-card-title class="px-4 py-3 d-flex align-center justify-space-between">
        <span class="text-subtitle-1 font-weight-bold">计划任务列表</span>
      </v-card-title>
    </v-card>
    <!-- 查询区 -->
    <v-card rounded="0" elevation="0" class="mb-4">
      <v-card-text class="px-4 py-5">
        <div class="d-flex align-center ga-3">
          <SearchField
            v-model="keywordInput"
            placeholder="搜索任务名称"
            class="query-search-field"
          />
          <v-checkbox
            v-model="includeUserTask"
            label="显示用户任务"
            density="compact"
            hide-details
            color="primary"
          />
          <v-btn color="primary" prepend-icon="mdi-refresh" @click="loadJobs">刷新</v-btn>
        </div>
      </v-card-text>
    </v-card>

    <!-- 任务列表 -->
    <v-card rounded="0" elevation="0" class="table-card">
      <v-data-table
        :headers="headers"
        :items="filteredJobs"
        :loading="loading"
        fixed-header
        class="batch-table text-body-2 table-hover-blue"
        loading-text="加载中..."
        no-data-text="暂无计划任务"
        items-per-page="-1"
        hide-default-footer
      >
        <template #item.jobName="{ item }">
          <div>
            <div class="d-flex align-center ga-2">
              <span class="font-weight-medium">{{ item.jobName }}</span>
              <v-chip
                size="x-small"
                label
                variant="tonal"
                :color="item.source === 'DEFINITION' ? 'primary' : 'secondary'"
                style="user-select: none"
              >
                {{ item.source === 'DEFINITION' ? '定义任务' : '动态任务' }}
              </v-chip>
            </div>
            <div v-if="item.description" class="text-caption text-medium-emphasis">
              {{ item.description }}
            </div>
          </div>
        </template>

        <template #item.cronExpression="{ item }">
          <div class="d-flex align-center ga-1">
            <span>{{ item.cronExpression || '—' }}</span>
            <v-btn
              v-if="item.source === 'DEFINITION'"
              icon="mdi-pencil"
              size="x-small"
              variant="text"
              title="编辑 Cron 表达式"
              @click="editCron(item)"
            />
          </div>
        </template>

        <template #item.enabled="{ item }">
          <v-switch
            :model-value="item.enabled"
            :disabled="item.source === 'DYNAMIC'"
            density="compact"
            hide-details
            color="primary"
            @update:modelValue="(val) => onToggleEnabled(item, !!val)"
          />
        </template>

        <template #item.lastExecution="{ item }">
          <div v-if="item.lastExecution">
            <div class="d-flex align-center ga-2">
              <v-chip
                size="x-small"
                label
                variant="tonal"
                :color="lastExecutionColor(item.lastExecution.status)"
                style="user-select: none"
              >
                {{ lastExecutionLabel(item.lastExecution.status) }}
              </v-chip>
              <span class="text-caption">
                {{ item.lastExecution.resultMessage || item.lastExecution.errorMessage }}
              </span>
            </div>
            <div class="text-caption text-medium-emphasis">
              {{ formatTime(item.lastExecution.startTime) }}
              <template v-if="item.lastExecution.durationMs != null">
                · {{ item.lastExecution.durationMs }}ms
              </template>
            </div>
          </div>
          <span v-else class="text-medium-emphasis">—</span>
        </template>

        <template #item.nextFireTime="{ item }">
          {{ formatTime(item.nextFireTime) || '—' }}
        </template>

        <template #item.actions="{ item }">
          <v-btn
            color="primary"
            size="small"
            variant="tonal"
            prepend-icon="mdi-play"
            @click="confirmTrigger(item)"
          >
            立即执行
          </v-btn>
        </template>
      </v-data-table>
    </v-card>

    <!-- Cron 编辑对话框 -->
    <v-dialog v-model="cronDialogVisible" max-width="440" persistent>
      <v-card>
        <v-card-title class="text-body-2 font-weight-bold">编辑 Cron 表达式</v-card-title>
        <v-card-text class="pt-4">
          <v-text-field
            v-model="cronInput"
            label="Cron 表达式（留空表示仅手动触发）"
            variant="outlined"
            density="compact"
            spellcheck="false"
            :error-messages="cronError ? [cronError] : []"
          />
        </v-card-text>
        <v-card-actions class="pa-4 pt-0">
          <v-spacer />
          <v-btn variant="text" @click="cronDialogVisible = false">取消</v-btn>
          <v-btn color="primary" :loading="cronSaving" @click="saveCron">保存</v-btn>
        </v-card-actions>
      </v-card>
    </v-dialog>
  </div>
</template>

<script setup lang="ts">
  import SearchField from '@/components/SearchField.vue'
  import { useShowYesNoDialog } from '@/composables/useComDialog'
  import { useToast } from '@/composables/useToast'
  import type { BatchJobAdminResponse } from '@/services/systemBatchService'
  import systemBatchService from '@/services/systemBatchService'
  import type BizError from '@/utils/bizErrorUtil'
  import '@styles/common.less'
  import { computed, onMounted, ref, watch } from 'vue'
  import type { DataTableHeader } from 'vuetify'

  const jobs = ref<BatchJobAdminResponse[]>([])
  const loading = ref(false)
  const keywordInput = ref('')
  // 用户计划任务（USER_TASK 分组）默认不显示，勾上才一起拉
  const includeUserTask = ref(false)

  // 按任务名称本地过滤（不区分大小写子串匹配）
  const filteredJobs = computed(() => {
    const keyword = keywordInput.value.trim().toLowerCase()
    if (!keyword) return jobs.value
    return jobs.value.filter((job) => job.jobName.toLowerCase().includes(keyword))
  })

  const headers: DataTableHeader[] = [
    { title: '任务名称', key: 'jobName' },
    { title: '分组', key: 'jobGroup' },
    { title: 'Cron 表达式', key: 'cronExpression' },
    { title: '状态', key: 'enabled', sortable: false },
    { title: '上次执行结果', key: 'lastExecution', sortable: false },
    { title: '下次执行时间', key: 'nextFireTime', sortable: false },
    { title: '操作', key: 'actions', sortable: false, width: 140 },
  ]

  const dialog = useShowYesNoDialog()
  const toast = useToast()

  // 加载任务列表
  const loadJobs = async () => {
    loading.value = true
    try {
      jobs.value = await systemBatchService.listJobs(includeUserTask.value)
    } catch (err) {
      const error = err as BizError
      toast.error(error.message)
    } finally {
      loading.value = false
    }
  }

  // 切换「显示用户任务」后重新拉取
  watch(includeUserTask, () => {
    void loadJobs()
  })

  // 启用/停用
  const onToggleEnabled = async (item: BatchJobAdminResponse, val: boolean) => {
    item.enabled = val
    try {
      await systemBatchService.setEnabled(item.jobName, item.jobGroup, val)
      toast.success(val ? '已启用' : '已停用')
      await loadJobs()
    } catch (err) {
      const error = err as BizError
      toast.error(error.message)
      // 回滚开关状态
      item.enabled = !val
    }
  }

  // 立即执行
  const confirmTrigger = (item: BatchJobAdminResponse) => {
    dialog.useShowYesNoDialog({
      title: '提示',
      message: `确认立即执行任务「${item.jobName}」吗？`,
      onConfirm: () => {
        void triggerNow(item)
      },
    })
  }
  const triggerNow = async (item: BatchJobAdminResponse) => {
    try {
      await systemBatchService.triggerNow(item.jobName, item.jobGroup)
      toast.success('已触发执行')
      await loadJobs()
    } catch (err) {
      const error = err as BizError
      toast.error(error.message)
    }
  }

  // Cron 编辑
  const cronDialogVisible = ref(false)
  const cronInput = ref('')
  const cronError = ref('')
  const cronSaving = ref(false)
  const editingJob = ref<BatchJobAdminResponse | null>(null)

  const editCron = (item: BatchJobAdminResponse) => {
    editingJob.value = item
    cronInput.value = item.cronExpression || ''
    cronError.value = ''
    cronDialogVisible.value = true
  }
  const saveCron = async () => {
    if (!editingJob.value) return
    cronSaving.value = true
    try {
      await systemBatchService.updateCron(
        editingJob.value.jobName,
        editingJob.value.jobGroup,
        cronInput.value
      )
      toast.success('Cron 已更新')
      cronDialogVisible.value = false
      await loadJobs()
    } catch (err) {
      const error = err as BizError
      cronError.value = error.message
    } finally {
      cronSaving.value = false
    }
  }

  // 展示辅助
  const lastExecutionColor = (status: string) => {
    if (status === 'SUCCESS') return 'success'
    if (status === 'FAILED') return 'error'
    return 'warning'
  }
  const lastExecutionLabel = (status: string) => {
    if (status === 'SUCCESS') return '成功'
    if (status === 'FAILED') return '失败'
    if (status === 'RUNNING') return '执行中'
    return status
  }
  // 后端 LocalDateTime 序列化为 ISO 字符串（如 2026-10-15T03:00:00）
  const formatTime = (value: string | null) => {
    if (!value) return ''
    return value.replace('T', ' ')
  }

  onMounted(() => {
    void loadJobs()
  })
</script>

<style scoped>
  .batch-panel {
    display: flex;
    flex-direction: column;
    height: calc(100% - 24px);
    min-height: 0;
  }

  /* 查询区：搜索框定宽，其余按顺序排布 */
  .query-search-field {
    max-width: 280px;
  }

  .table-card {
    flex: 1;
    min-height: 0;
    display: flex;
    flex-direction: column;
  }

  .batch-table {
    flex: 1;
    min-height: 0;
    display: flex;
    flex-direction: column;
  }
  .batch-table :deep(.v-table) {
    flex: 1;
    min-height: 0;
    display: flex;
    flex-direction: column;
  }
  /* 只有表格内容（表体）滚动，表头保持可见 */
  .batch-table :deep(.v-table__wrapper) {
    flex: 1;
    min-height: 0;
    overflow-y: auto;
  }
</style>
