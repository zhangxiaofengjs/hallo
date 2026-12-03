<!--
  CronEditorDialog — 触发时间编辑器

  从 ScheduledTaskFormDialog 的 cron 输入框（铅笔按钮）打开，用控件选出
  「时间 + 重复样式」并实时预览 cron 表达式与中文含义；确定后把表达式回传给调用方。
  重复样式：不重复（7 段带年份，只触发一次，默认）/ 每天 / 每周 / 每月。
  超出这些规则的表达式（如每 30 分钟但跨小时步进）仍可在输入框手工填写，
  这里反解不出来时按尽力回填，并提示改选会覆盖原表达式。

  Props:
    modelValue   可见性（v-model）
    expression   打开时的初始 cron 表达式

  Events:
    update:modelValue  可见性变化
    confirm           确定，参数为拼好的 cron 表达式
-->
<template>
  <Dialog
    v-model="visible"
    title="触发时间"
    :max-width="520"
    persistent
    :confirm-disabled="!canConfirm"
    @confirm="handleConfirm"
  >
    <v-card-text>
      <label>时间</label>
      <!-- 不重复只有一个时刻，用不上这两种模式 -->
      <v-radio-group
        v-if="!isOneShot"
        v-model="state.timeMode"
        inline
        hide-details
        density="compact"
        color="primary"
        class="mt-1 mb-2"
      >
        <v-radio
          v-for="item in TIME_MODE_LIST"
          :key="item.value"
          :label="item.label"
          :value="item.value"
          color="primary"
        />
      </v-radio-group>

      <div class="d-flex align-center flex-wrap ga-2" :class="{ 'mt-1': isOneShot }">
        <!-- 不重复：日期排在时刻前面 -->
        <v-text-field
          v-if="isOneShot"
          v-model="state.oneShotDate"
          type="date"
          variant="outlined"
          density="compact"
          hide-details
          class="cron-date-field"
        />
        <v-text-field
          v-model="state.startTime"
          type="time"
          variant="outlined"
          density="compact"
          hide-details
          class="cron-time-field"
        />
        <template v-if="isRange">
          <span>到</span>
          <v-text-field
            v-model="state.endTime"
            type="time"
            variant="outlined"
            density="compact"
            hide-details
            class="cron-time-field"
          />
          <span>每</span>
          <v-select
            v-model="state.intervalMinutes"
            :items="INTERVAL_LIST"
            item-title="label"
            item-value="value"
            variant="outlined"
            density="compact"
            hide-details
            class="cron-interval-field"
          />
        </template>
      </div>

      <label class="mt-4">重复样式</label>
      <v-radio-group
        v-model="state.repeatType"
        inline
        hide-details
        density="compact"
        color="primary"
        class="mt-1 mb-2"
      >
        <v-radio
          v-for="item in REPEAT_TYPE_LIST"
          :key="item.value"
          :label="item.label"
          :value="item.value"
          color="primary"
        />
      </v-radio-group>

      <div v-if="state.repeatType === CronRepeatTypeEnum.WEEKLY" class="cron-picker">
        <div class="cron-picker-title">星期几（可多选）</div>
        <div class="cron-check-grid cron-check-grid--week">
          <v-checkbox
            v-for="item in CRON_WEEKDAYS"
            :key="item.value"
            :model-value="state.weekdays.includes(item.value)"
            :label="item.label"
            color="primary"
            density="compact"
            hide-details
            class="cron-check-item"
            @update:model-value="toggleWeekday(item.value)"
          />
        </div>
      </div>

      <div v-else-if="state.repeatType === CronRepeatTypeEnum.MONTHLY" class="cron-picker">
        <div class="cron-picker-title">每月几号（可多选）</div>
        <div class="cron-check-grid cron-check-grid--day">
          <v-checkbox
            v-for="item in MONTH_DAY_LIST"
            :key="item.value"
            :model-value="state.monthDays.includes(item.value)"
            :label="item.label"
            color="primary"
            density="compact"
            hide-details
            class="cron-check-item"
            @update:model-value="toggleMonthDay(item.value)"
          />
          <v-checkbox
            :model-value="state.lastDayOfMonth"
            label="最后一天"
            color="primary"
            density="compact"
            hide-details
            class="cron-check-item cron-check-item--last"
            @update:model-value="toggleLastDayOfMonth"
          />
        </div>
      </div>

      <!-- 反解不出来的表达式：改选控件就会覆盖它，先说一声 -->
      <div v-if="legacyHint" class="cron-hint">当前表达式认不出来，下面选出的规则会覆盖它</div>

      <div class="cron-preview mt-3">
        <div v-if="validationError" class="cron-preview-error">{{ validationError }}</div>
        <template v-else>
          <div class="cron-preview-line cron-preview-expression">{{ previewCron }}</div>
          <div class="cron-preview-line">{{ previewText }}</div>
        </template>
      </div>
    </v-card-text>

    <template #actions>
      <v-divider />
      <v-card-actions>
        <v-spacer />
        <v-btn color="grey" variant="flat" size="small" @click="visible = false">取消</v-btn>
        <v-btn
          color="primary"
          variant="flat"
          size="small"
          :disabled="!canConfirm"
          @click="handleConfirm"
        >
          确定
        </v-btn>
      </v-card-actions>
    </template>
  </Dialog>
</template>

<script setup lang="ts">
  import Dialog from '@/components/Dialog.vue'
  import { CronRepeatTypeEnum, CronTimeModeEnum } from '@/enums/scheduledTaskEnum'
  import type { CronEditorState } from '@/types/scheduledTask'
  import {
    buildCron,
    CRON_WEEKDAYS,
    describeCron,
    isOneShotInPast,
    parseCron,
  } from '@/utils/cronUtil'
  import { clientTimeZone, formatDate } from '@/utils/dateUtil'
  import { computed, ref, watch } from 'vue'

  // 时间模式 / 重复样式 / 间隔 的选项
  const TIME_MODE_LIST = [
    { label: '某个时刻', value: CronTimeModeEnum.POINT },
    { label: '一段时间内重复', value: CronTimeModeEnum.RANGE },
  ]
  const REPEAT_TYPE_LIST = [
    { label: '不重复', value: CronRepeatTypeEnum.NONE },
    { label: '每天', value: CronRepeatTypeEnum.DAILY },
    { label: '每周', value: CronRepeatTypeEnum.WEEKLY },
    { label: '每月', value: CronRepeatTypeEnum.MONTHLY },
  ]
  const INTERVAL_LIST = [5, 10, 15, 30, 60, 120].map((minutes) => ({
    label: minutes < 60 ? `${minutes} 分钟` : `${minutes / 60} 小时`,
    value: minutes,
  }))
  const MONTH_DAY_LIST = Array.from({ length: 31 }, (_, index) => ({
    label: String(index + 1),
    value: index + 1,
  }))

  interface Props {
    modelValue: boolean
    // 打开时的初始表达式
    expression?: string
  }

  const props = defineProps<Props>()
  const emit = defineEmits<{
    'update:modelValue': [value: boolean]
    confirm: [cron: string]
  }>()

  const visible = computed({
    get: () => props.modelValue,
    set: (val: boolean) => emit('update:modelValue', val),
  })

  /** 空白状态：表达式认不出时用它，等用户按铅笔重选 */
  const blankState = (): CronEditorState => ({
    timeMode: CronTimeModeEnum.POINT,
    startTime: '',
    endTime: '',
    intervalMinutes: 30,
    repeatType: CronRepeatTypeEnum.NONE,
    oneShotDate: '',
    weekdays: [],
    monthDays: [],
    lastDayOfMonth: false,
  })

  /** 初始状态：没有表达式时用 —— 不重复 + 今天此刻往后一小时（跨零点用换算后的日期） */
  const initialState = (): CronEditorState => {
    const target = new Date(Date.now() + 60 * 60 * 1000)
    return {
      ...blankState(),
      startTime: target.toTimeString().slice(0, 5),
      oneShotDate: formatDate(target, 'yyyy-MM-dd'),
    }
  }

  const state = ref<CronEditorState>(initialState())
  // 传入的表达式编辑器表示不了，提示用户改选会覆盖
  const legacyHint = ref(false)

  const isOneShot = computed(() => state.value.repeatType === CronRepeatTypeEnum.NONE)
  const isRange = computed(
    () => state.value.timeMode === CronTimeModeEnum.RANGE && !isOneShot.value
  )

  // 打开时处理传入的表达式：空 → 初始值；认不出 → 空白状态（提示改选会覆盖）；认得 → 反解结果
  watch(visible, (currentVisible) => {
    if (!currentVisible) return
    const expression = (props.expression || '').trim()
    if (!expression) {
      state.value = initialState()
      legacyHint.value = false
      return
    }
    const parsed = parseCron(expression)
    state.value = parsed ?? blankState()
    legacyHint.value = !parsed
  })

  // 不重复只有一个时刻，切过去时把模式收回「某个时刻」
  watch(isOneShot, (current) => {
    if (current) state.value.timeMode = CronTimeModeEnum.POINT
  })

  const toggleValue = (values: number[], value: number): number[] =>
    values.includes(value) ? values.filter((item) => item !== value) : [...values, value]

  const toggleWeekday = (value: number) => {
    state.value.weekdays = toggleValue(state.value.weekdays, value)
  }

  const toggleMonthDay = (value: number) => {
    state.value.monthDays = toggleValue(state.value.monthDays, value)
  }

  const toggleLastDayOfMonth = () => {
    state.value.lastDayOfMonth = !state.value.lastDayOfMonth
  }

  const validationError = computed(() => {
    const current = state.value
    if (!current.startTime) return '请选择时间'
    if (isOneShot.value) {
      if (!current.oneShotDate) return '请选择日期'
      if (isOneShotInPast(current)) return '时间要晚于当前时间'
      return ''
    }
    if (isRange.value) {
      if (!current.endTime) return '请选择结束时间'
      if (current.endTime <= current.startTime) {
        return '结束时间要晚于开始时间'
      }
    }
    if (current.repeatType === CronRepeatTypeEnum.WEEKLY && !current.weekdays.length) {
      return '至少选一个星期'
    }
    if (
      current.repeatType === CronRepeatTypeEnum.MONTHLY &&
      !current.monthDays.length &&
      !current.lastDayOfMonth
    ) {
      return '至少选一个日期'
    }
    return ''
  })

  const previewCron = computed(() => (validationError.value ? '' : buildCron(state.value)))
  const previewText = computed(() =>
    validationError.value ? '' : describeCron(state.value, clientTimeZone())
  )
  const canConfirm = computed(() => !validationError.value && !!previewCron.value)

  const handleConfirm = () => {
    if (!canConfirm.value) return
    emit('confirm', previewCron.value)
    visible.value = false
  }
</script>

<style scoped>
  /* 字段分组标题：比控件文字小一号（与设计稿一致） */
  label {
    display: block;
    font-size: 13px;
    color: rgba(var(--v-theme-on-surface), 0.7);
  }

  /* 控件宽度：日期 / 时刻 / 间隔各限一档，别把卡片撑满 */
  .cron-date-field {
    max-width: 165px;
  }

  .cron-time-field {
    max-width: 150px;
  }

  .cron-interval-field {
    max-width: 130px;
  }

  /* 原生日期/时间控件的时钟图标、上下箭头是浏览器画的，Vuetify 管不到
     → 黑天模式下让浏览器按深色画（否则深色图标贴在近黑底上看不清） */
  :global(html.theme-dark) .cron-date-field :deep(input),
  :global(html.theme-dark) .cron-time-field :deep(input) {
    color-scheme: dark;
  }

  /* 勾选区：浅底块 + 平铺换行（不横向滚动） */
  .cron-picker {
    padding: 8px 10px;
    border-radius: 4px;
    background: rgba(var(--v-border-color), 0.06);
  }

  .cron-picker-title {
    color: rgba(var(--v-theme-on-surface), 0.6);
    font-size: 12px;
  }

  .cron-check-grid {
    display: flex;
    flex-wrap: wrap;
    padding-top: 2px;
  }

  .cron-check-item {
    flex: 0 0 auto;
  }

  /* v-checkbox 的 .v-selection-control 高度取 --v-input-control-height（compact=40px），
     31 个号码会撑得很高 → 压到 32px */
  .cron-check-item :deep(.v-selection-control) {
    min-height: 32px;
  }

  .cron-check-grid--week .cron-check-item {
    min-width: 52px;
  }

  .cron-check-grid--day .cron-check-item {
    min-width: 50px;
  }

  .cron-check-grid--day .cron-check-item--last {
    min-width: 88px;
  }

  .cron-hint {
    margin-top: 10px;
    color: rgb(var(--v-theme-warning));
    font-size: 12px;
  }

  /* 结果预览：与勾选区同一种浅底块 */
  .cron-preview {
    padding: 6px 10px;
    border-radius: 4px;
    background: rgba(var(--v-border-color), 0.06);
  }

  .cron-preview-line {
    color: rgba(var(--v-theme-on-surface), 0.87);
    font-size: 13px;
    line-height: 20px;
  }

  .cron-preview-expression {
    color: rgb(var(--v-theme-primary));
  }

  .cron-preview-error {
    color: rgb(var(--v-theme-error));
    font-size: 12px;
  }
</style>
