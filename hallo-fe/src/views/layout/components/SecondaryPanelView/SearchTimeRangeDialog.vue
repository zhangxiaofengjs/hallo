<template>
  <v-menu
    v-model="menuOpen"
    location="bottom end"
    :close-on-content-click="false"
  >
    <template #activator="{ props: menuProps }">
      <v-btn
        v-bind="menuProps"
        class="search-date-trigger"
        variant="text"
        size="small"
        density="compact"
        prepend-icon="mdi-calendar-range"
        :title="dateRangeLabel"
      >
        {{ dateRangeLabel }}
      </v-btn>
    </template>
    <v-card
      class="search-date-card"
      width="280"
      elevation="8"
    >
      <v-card-text class="search-date-content">
        <div class="search-date-title">搜索时间范围</div>
        <div class="search-date-presets">
          <v-chip
            size="small"
            color="primary"
            :variant="selectedPreset === 'all' ? 'tonal' : 'outlined'"
            @click="selectDatePreset('all')"
          >
            全部时间
          </v-chip>
          <v-chip
            size="small"
            color="primary"
            :variant="selectedPreset === 'today' ? 'tonal' : 'outlined'"
            @click="selectDatePreset('today')"
          >
            今天
          </v-chip>
          <v-chip
            size="small"
            color="primary"
            :variant="selectedPreset === '7d' ? 'tonal' : 'outlined'"
            @click="selectDatePreset('7d')"
          >
            近 7 天
          </v-chip>
          <v-chip
            size="small"
            color="primary"
            :variant="selectedPreset === '30d' ? 'tonal' : 'outlined'"
            @click="selectDatePreset('30d')"
          >
            近 30 天
          </v-chip>
        </div>

        <v-divider class="search-date-divider" />
        <div class="search-date-section-label">自定义范围</div>
        <div class="search-date-fields">
          <label class="search-date-field">
            <span class="search-date-field-label">开始</span>
            <input
              v-model="filterStartDate"
              class="search-date-input"
              type="date"
              aria-label="开始日期"
              @input="selectedPreset = 'custom'"
            />
          </label>
          <label class="search-date-field">
            <span class="search-date-field-label">结束</span>
            <input
              v-model="filterEndDate"
              class="search-date-input"
              type="date"
              aria-label="结束日期"
              @input="selectedPreset = 'custom'"
            />
          </label>
        </div>
        <v-btn
          class="search-date-apply"
          color="primary"
          variant="flat"
          block
          rounded="lg"
          @click="applyDateRange"
        >
          应用日期
        </v-btn>
      </v-card-text>
    </v-card>
  </v-menu>
</template>

<script lang="ts" setup>
  import { computed, ref } from 'vue'
  import { globalToast } from '@/composables/useToast'

  const props = defineProps<{
    initialStartTime?: string
    initialEndTime?: string
  }>()

  const emit = defineEmits<{
    apply: [startTime?: string, endTime?: string]
  }>()

  const menuOpen = ref(false)
  const appliedStartTime = ref(props.initialStartTime)
  const appliedEndTime = ref(props.initialEndTime)
  const filterStartDate = ref(props.initialStartTime?.slice(0, 10) ?? '')
  const filterEndDate = ref(props.initialEndTime?.slice(0, 10) ?? '')
  const selectedPreset = ref<'all' | 'today' | '7d' | '30d' | 'custom'>(
    props.initialStartTime && props.initialEndTime ? 'custom' : 'all'
  )

  const formatDateInput = (date: Date) => {
    const year = date.getFullYear()
    const month = String(date.getMonth() + 1).padStart(2, '0')
    const day = String(date.getDate()).padStart(2, '0')
    return `${year}-${month}-${day}`
  }

  const shiftDateInput = (value: string, days: number) => {
    const [year, month, day] = value.split('-').map(Number)
    return formatDateInput(new Date(year, month - 1, day + days))
  }

  const dateRangeLabel = computed(() => {
    if (!appliedStartTime.value || !appliedEndTime.value) return '全部时间'
    const start = appliedStartTime.value.slice(5, 10).replace('-', '/')
    const endDate = shiftDateInput(appliedEndTime.value.slice(0, 10), -1)
    return `${start} - ${endDate.slice(5, 10).replace('-', '/')}`
  })

  const selectDatePreset = (preset: 'all' | 'today' | '7d' | '30d') => {
    selectedPreset.value = preset
    if (preset === 'all') {
      filterStartDate.value = ''
      filterEndDate.value = ''
      return
    }
    const today = formatDateInput(new Date())
    const days = preset === 'today' ? 1 : preset === '7d' ? 7 : 30
    filterStartDate.value = shiftDateInput(today, 1 - days)
    filterEndDate.value = today
  }

  const applyDateRange = () => {
    const start = filterStartDate.value
    const end = filterEndDate.value
    if (!start && !end) {
      appliedStartTime.value = undefined
      appliedEndTime.value = undefined
      menuOpen.value = false
      emit('apply')
      return
    }
    if (!start || !end) {
      globalToast.warning('请同时选择开始日期和结束日期')
      return
    }
    if (start > end) {
      globalToast.warning('开始日期不能晚于结束日期')
      return
    }
    appliedStartTime.value = `${start}T00:00:00`
    appliedEndTime.value = `${shiftDateInput(end, 1)}T00:00:00`
    menuOpen.value = false
    emit('apply', appliedStartTime.value, appliedEndTime.value)
  }
</script>

<style scoped>
  .search-date-trigger {
    flex-shrink: 0;
    margin-left: 4px;
    color: rgba(var(--v-theme-on-surface), 0.6);
    text-transform: none;
    letter-spacing: 0;
  }

  .search-date-trigger:hover {
    color: rgb(var(--v-theme-primary));
  }

  .search-date-card {
    overflow: hidden;
  }

  .search-date-content {
    padding: 12px;
  }

  .search-date-title {
    margin-bottom: 10px;
    font-size: 13px;
    font-weight: 600;
    color: rgba(var(--v-theme-on-surface), 0.85);
  }

  .search-date-presets {
    display: grid;
    grid-template-columns: repeat(2, minmax(0, 1fr));
    gap: 8px;
  }

  .search-date-presets :deep(.v-chip) {
    justify-content: center;
  }

  .search-date-divider {
    margin: 12px 0 10px;
  }

  .search-date-section-label {
    margin-bottom: 6px;
    font-size: 12px;
    font-weight: 600;
    color: rgba(var(--v-theme-on-surface), 0.6);
  }

  .search-date-fields {
    display: grid;
    grid-template-columns: repeat(2, minmax(0, 1fr));
    gap: 6px;
  }

  .search-date-field {
    display: flex;
    flex-direction: column;
    gap: 4px;
    min-width: 0;
  }

  .search-date-field-label {
    font-size: 11px;
    color: rgba(var(--v-theme-on-surface), 0.5);
  }

  .search-date-input {
    width: 100%;
    height: 32px;
    padding: 0 7px;
    border: 1px solid rgba(var(--v-theme-on-surface), 0.2);
    border-radius: 6px;
    outline: none;
    background: transparent;
    color: rgba(var(--v-theme-on-surface), 0.85);
    font-family: inherit;
    font-size: 12px;
    box-sizing: border-box;
    color-scheme: light;
    transition:
      border-color 0.15s,
      box-shadow 0.15s;
  }

  .search-date-input:hover {
    border-color: rgba(var(--v-theme-on-surface), 0.4);
  }

  .search-date-input:focus {
    border-color: rgb(var(--v-theme-primary));
    box-shadow: 0 0 0 2px rgba(var(--v-theme-primary), 0.12);
  }

  html.theme-dark .search-date-input {
    color-scheme: dark;
  }

  .search-date-apply {
    margin-top: 10px;
    text-transform: none;
    letter-spacing: 0;
  }
</style>
