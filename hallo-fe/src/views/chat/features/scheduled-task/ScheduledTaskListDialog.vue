<template>
  <Dialog v-model="visible" title="任务提醒" :max-width="1280" persistent>
    <v-card-text>
      <v-data-table
        :headers="headers"
        :items="displayTasks"
        :loading="loading"
        item-value="id"
        fixed-header
        height="360"
        hover
        class="text-body-2 table-hover-blue"
        loading-text="加载中..."
        no-data-text="暂无任务"
      >
        <template #item.num="{ index }">
          {{ index + 1 }}
        </template>

        <template #item.cronExpression="{ item }">
          <!-- 显示中文含义（含任务时区）；悬停可看原始 cron（认不出的表达式直接显示原串） -->
          <span :title="item.cronExpression">{{ describeTask(item) }}</span>
        </template>

        <template #item.fireTimes="{ item }">
          <div class="fire-times">
            <div>
              <span class="fire-times-label">上次</span>
              {{ formatDate(item.lastFireTime, 'yyyy-MM-dd HH:mm') || '——' }}
            </div>
            <div>
              <span class="fire-times-label">下次</span>
              {{ formatDate(item.nextFireTime, 'yyyy-MM-dd HH:mm') || '——' }}
            </div>
          </div>
        </template>

        <template #item.status="{ item }">
          <v-chip
            size="small"
            label
            variant="tonal"
            :color="STATUS_MAP[item.status]?.color ?? 'grey'"
            style="user-select: none"
          >
            {{ STATUS_MAP[item.status]?.label ?? '未知' }}
          </v-chip>
        </template>

        <!-- 末列：修改 / 删除 -->
        <template #item.actions="{ item }">
          <div class="d-flex justify-end">
            <v-btn
              icon="mdi-pencil"
              size="small"
              variant="text"
              color="primary"
              title="修改"
              @click="emit('edit', item)"
            />
            <v-btn
              icon="mdi-delete"
              size="small"
              variant="text"
              color="error"
              title="删除"
              @click="confirmDelete(item)"
            />
          </div>
        </template>

        <!-- 新增 + 是否显示无效提醒 放页脚左侧，和分页同一行 -->
        <template #footer.prepend>
          <div class="d-flex align-center ga-4 me-auto">
            <v-btn color="primary" prepend-icon="mdi-plus" @click="emit('add')">新增</v-btn>
            <v-switch
              v-model="showExpired"
              label="显示无效提醒"
              color="primary"
              density="compact"
              hide-details
              inset
              class="expired-switch"
            />
          </div>
        </template>
      </v-data-table>
    </v-card-text>
  </Dialog>
</template>

<script setup lang="ts">
  import Dialog from '@/components/Dialog.vue'
  import { useComDialog } from '@/composables/useComDialog'
  import { useToast } from '@/composables/useToast'
  import { ScheduledTaskStatusEnum } from '@/enums/scheduledTaskEnum'
  import scheduledTaskService from '@/services/scheduledTaskService'
  import type { ScheduledTask } from '@/types/scheduledTask'
  import type BizError from '@/utils/bizErrorUtil'
  import { describeCronInZone, parseCron } from '@/utils/cronUtil'
  import { clientTimeZone, formatDate, timeZoneLabel } from '@/utils/dateUtil'
  import '@styles/common.less'
  import { computed, onMounted, ref, watch } from 'vue'
  import type { DataTableHeader } from 'vuetify'

  // 提醒开关 → 展示文案与颜色
  const STATUS_MAP: Record<string, { label: string; color: string }> = {
    [ScheduledTaskStatusEnum.ACTIVE]: { label: '是', color: 'success' },
    [ScheduledTaskStatusEnum.UNACTIVE]: { label: '否', color: 'grey' },
    [ScheduledTaskStatusEnum.EXPIRED]: { label: '已失效', color: 'grey' },
  }

  interface Props {
    modelValue: boolean
    /** 打开一览的会话类型：GROUP / USER；空则显示全部任务 */
    chatType?: string | null
    /** 群聊时的群 uid：一览只显示提醒到这个群的任务 */
    targetUid?: string | null
  }

  const props = defineProps<Props>()
  const emit = defineEmits<{
    'update:modelValue': [value: boolean]
    add: []
    edit: [task: ScheduledTask]
    /** 挂载后把刷新方法交给命令式调用方：新建/编辑保存后由它触发重拉 */
    ready: [reload: () => Promise<void>]
  }>()

  const dialog = useComDialog()
  const toast = useToast()

  const tasks = ref<ScheduledTask[]>([])
  const loading = ref(false)
  /** 是否把已失效的提醒也列出来；默认只看仍然有效的任务 */
  const showExpired = ref(false)

  const visible = computed({
    get: () => props.modelValue,
    set: (val: boolean) => emit('update:modelValue', val),
  })

  const displayTasks = computed(() =>
    showExpired.value
      ? tasks.value
      : tasks.value.filter((task) => task.status !== ScheduledTaskStatusEnum.EXPIRED)
  )

  const viewerTimeZone = clientTimeZone()

  const headers: DataTableHeader[] = [
    { title: 'No.', key: 'num', sortable: false, width: 56 },
    { title: '事件描述', key: 'requirement', minWidth: 320 },
    { title: '提醒', key: 'status', minWidth: 80 },
    // 触发规则统一按客户端时区展示（时间值也换算），时区写到表头
    { title: `触发规则（${timeZoneLabel(viewerTimeZone)}）`, key: 'cronExpression', width: 300 },
    // 上次 / 下次触发合并成一列，单元格内上下两行；时间按本机时区展示，表头带上时区名
    {
      title: `触发时间（${timeZoneLabel(viewerTimeZone)}）`,
      key: 'fireTimes',
      sortable: false,
      width: 200,
    },
    { title: '操作', key: 'actions', sortable: false, width: 96, align: 'center' },
  ]

  // 触发规则：编辑器能认出的显示中文含义（统一换算到客户端时区），认不出的直接显示原表达式
  const describeTask = (task: ScheduledTask) => {
    const parsed = parseCron(task.cronExpression)
    return parsed
      ? describeCronInZone(
          parsed,
          task.timeZone,
          viewerTimeZone,
          task.nextFireTime ?? task.lastFireTime
        )
      : task.cronExpression
  }

  const loadTasks = async () => {
    loading.value = true
    try {
      // 按当前会话的提醒目标过滤（群聊看本群，私聊看发给自己的）
      tasks.value = await scheduledTaskService.listTasks(
        props.chatType ?? null,
        props.targetUid ?? null
      )
    } catch (err) {
      toast.error((err as BizError).message)
    } finally {
      loading.value = false
    }
  }

  const confirmDelete = (task: ScheduledTask) => {
    dialog.showYesNo({
      title: '提示',
      text: `确认删除提醒「${task.requirement}」吗？`,
      onConfirm: () => {
        void deleteTask(task.id)
      },
    })
  }

  const deleteTask = async (id: number) => {
    try {
      await scheduledTaskService.deleteTask(id)
      toast.success('删除成功')
      await loadTasks()
    } catch (err) {
      toast.error((err as BizError).message)
    }
  }

  // 每次打开都重新拉取；打开状态下切换会话范围（如机器人再次推来一览）也要重拉
  watch(
    [visible, () => props.chatType, () => props.targetUid],
    ([currentVisible]) => {
      if (currentVisible) {
        // 默认不显示无效提醒：每次打开（或切换范围）都回到关闭状态
        showExpired.value = false
        void loadTasks()
      }
    },
    // 命令式挂载时初始 modelValue 就是 true，不会再有「关闭 → 打开」的变化
    { immediate: true }
  )

  onMounted(() => emit('ready', loadTasks))
</script>

<style scoped>
  .fire-times {
    font-size: 12px;
    line-height: 1.5;
    white-space: nowrap;
  }

  .fire-times-label {
    margin-right: 4px;
    color: rgba(var(--v-theme-on-surface), 0.55);
  }

  .expired-switch {
    flex: 0 0 auto;
    margin: 0;
  }

  .expired-switch :deep(.v-input__control),
  .expired-switch :deep(.v-selection-control) {
    min-height: 32px;
  }

  .expired-switch :deep(.v-label) {
    font-size: 12px;
    color: rgba(var(--v-theme-on-surface), 0.7);
    white-space: nowrap;
  }
</style>
