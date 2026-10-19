/**
 * 计划任务 cron 表达式工具 —— 拼装 / 反解 / 中文描述
 *
 * 编辑器覆盖的规则：不重复（7 段表达式带年份，只触发一次）/ 每天 / 每周 / 每月，
 * 时间可以是某个时刻，或一段时间内按固定间隔重复（整分钟触发，秒位固定 0）。
 * 超出这些规则的表达式仍可由用户手工输入，parseCron 会尽力回填并把 representable 置为
 * false，由调用方提示「改选会覆盖原表达式」。
 *
 * Quartz 表达式为 6 段（秒 分 时 日 月 周）或 7 段（多一个年），「日」「周」必须有一个是 ?。
 */
import { CronRepeatTypeEnum, CronTimeModeEnum } from '@/enums/scheduledTaskEnum'
import type { CronEditorState } from '@/types/scheduledTask'
import { clientTimeZone, parseDateText, timeZoneLabel } from '@/utils/dateUtil'

// 星期：按周一到周日排列（Quartz 取值 1=周日 … 7=周六），展示与描述都用这个顺序
export const CRON_WEEKDAYS = [
  { value: 2, label: '一' },
  { value: 3, label: '二' },
  { value: 4, label: '三' },
  { value: 5, label: '四' },
  { value: 6, label: '五' },
  { value: 7, label: '六' },
  { value: 1, label: '日' },
]
const WEEKDAY_ORDER = CRON_WEEKDAYS.map((item) => item.value)
const WEEKDAY_LABEL = new Map(CRON_WEEKDAYS.map((item) => [item.value, item.label]))

// 每月几号的展示顺序
const MONTH_DAY_ORDER = Array.from({ length: 31 }, (_, index) => index + 1)

// 秒位固定 0：编辑器只支持整分钟触发
const SECOND_FIELD = '0'

const MINUTE_PER_HOUR = 60
const LAST_MINUTE = 59
const LAST_HOUR = 23
const LAST_DAY = 31
const LAST_MONTH = 12

const DEFAULT_INTERVAL_MINUTES = 30

/** 不重复的日期 + 时刻是否已过去（空/非法日期按「不可用」处理，由调用方另外提示） */
export function isOneShotInPast(state: CronEditorState, now: Date = new Date()): boolean {
  const date = parseDateText(state.oneShotDate)
  if (!date) return true
  const [hour, minute] = toTimeMinutes(state.startTime)
  const target = new Date(date.getFullYear(), date.getMonth(), date.getDate(), hour, minute)
  return target.getTime() <= now.getTime()
}

/** 编辑状态拼成 cron 表达式 */
export function buildCron(state: CronEditorState): string {
  const [minuteField, hourField] = buildTimeFields(state)
  const [dayOfMonthField, dayOfWeekField] = buildDayFields(state)
  if (state.repeatType !== CronRepeatTypeEnum.NONE) {
    return [SECOND_FIELD, minuteField, hourField, dayOfMonthField, '*', dayOfWeekField].join(' ')
  }
  // 不重复：月份定死 + 带年份，Quartz 只在这一天触发一次
  // 日期非法时兜底 1 月 1 日 / 今年（对话框校验过后不会走到这里）
  const date = parseDateText(state.oneShotDate)
  const month = date ? date.getMonth() + 1 : 1
  const year = date ? date.getFullYear() : new Date().getFullYear()
  return [
    SECOND_FIELD,
    minuteField,
    hourField,
    dayOfMonthField,
    String(month),
    dayOfWeekField,
    String(year),
  ].join(' ')
}

/** 编辑状态的中文含义；传了时区就在末尾带上时区名，用于对话框预览 / 一览 */
export function describeCron(state: CronEditorState, timeZone?: string): string {
  const text = describeCronText(state)
  return timeZone ? `${text}（${timeZoneLabel(timeZone)}）` : text
}

/** 规则本身的中文含义（不含时区名） */
function describeCronText(state: CronEditorState): string {
  if (state.repeatType === CronRepeatTypeEnum.NONE) {
    return `${describeDate(state.oneShotDate)} ${state.startTime}`
  }
  return `${describeRepeat(state)} ${describeTime(state)}`
}

/**
 * 把 cron 的中文含义统一按客户端时区展示：
 * 时间值按任务时区与客户端时区的偏移换算（日期 / 星期随之平移）。
 *
 * <p>返回的文案不带时区名：一览里所有规则都换算到同一个客户端时区，时区写到表头即可。
 *
 * @param referenceMillis 任务的实际触发时刻（优先下次触发）：一次性任务和带夏令时的时区用它换算更准确
 */
export function describeCronInZone(
  state: CronEditorState,
  fromTimeZone?: string | null,
  toTimeZone?: string | null,
  referenceMillis?: number | null
): string {
  const toZone = toTimeZone || clientTimeZone()
  if (!fromTimeZone || fromTimeZone === toZone) {
    return describeCronText(state)
  }
  const reference = referenceMillis ? new Date(referenceMillis) : new Date()
  try {
    // 一次性任务直接用真实触发时刻换到客户端时区，避免手工拼日期
    if (state.repeatType === CronRepeatTypeEnum.NONE && referenceMillis) {
      const local = formatInstantInZone(reference, toZone)
      return `${describeDate(local.date)} ${local.time}`
    }
    return describeCronText(convertCronStateToZone(state, fromTimeZone, toZone, reference))
  } catch {
    // 时区数据异常时退回任务原时区，至少不显示错误的时间
    return describeCronText(state)
  }
}

/**
 * cron 表达式反解成编辑状态；编辑器表示不了时返回 null（由调用方决定回退到什么状态）
 */
export function parseCron(expression: string): CronEditorState | null {
  const fields = expression.trim().split(/\s+/).filter(Boolean)
  // Quartz 6 段（秒 分 时 日 月 周）或 7 段（多一个年）
  if (fields.length !== 6 && fields.length !== 7) return null

  const [
    secondField,
    minuteField,
    hourField,
    dayOfMonthField,
    monthField,
    dayOfWeekField,
    yearField,
  ] = fields
  if (secondField !== SECOND_FIELD) return null

  const time = parseTimeFields(minuteField, hourField)
  if (!time) return null

  // 带年份（且年份不是 *）的 7 段表达式 = 不重复
  const isOneShot = yearField !== undefined && yearField !== '*'
  const repeat = isOneShot
    ? parseOneShotFields(dayOfMonthField, monthField, dayOfWeekField, yearField)
    : parseDayFields(dayOfMonthField, dayOfWeekField)
  if (!repeat) return null

  // 不重复只支持单个时刻；其余规则月份必须是每月
  if (isOneShot ? time.timeMode !== CronTimeModeEnum.POINT : monthField !== '*') return null

  return {
    timeMode: CronTimeModeEnum.POINT,
    startTime: '',
    endTime: '',
    intervalMinutes: DEFAULT_INTERVAL_MINUTES,
    repeatType: CronRepeatTypeEnum.NONE,
    oneShotDate: '',
    weekdays: [],
    monthDays: [],
    lastDayOfMonth: false,
    ...time,
    ...repeat,
  }
}

/** 时间部分的 cron 字段：分 时 */
function buildTimeFields(state: CronEditorState): [string, string] {
  const [startHour, startMinute] = toTimeMinutes(state.startTime)
  // 不重复只可能是某一个时刻
  if (state.timeMode === CronTimeModeEnum.POINT || state.repeatType === CronRepeatTypeEnum.NONE) {
    return [String(startMinute), String(startHour)]
  }

  const [endHour] = toTimeMinutes(state.endTime)
  // 分钟位：间隔不足 1 小时的从起始分钟起按步进触发，整小时倍数的只在起始分钟触发
  const minuteStep = state.intervalMinutes < MINUTE_PER_HOUR ? state.intervalMinutes : 1
  const hourStep =
    state.intervalMinutes < MINUTE_PER_HOUR ? 1 : state.intervalMinutes / MINUTE_PER_HOUR
  const minuteField = minuteStep > 1 ? `${startMinute}/${minuteStep}` : String(startMinute)
  const hourField = buildHourField(startHour, endHour, hourStep)
  return [minuteField, hourField]
}

/** 小时位：单点写 n，区间写 a-b，按 N 小时步进写 a-b/N，全天写 * 或 * /N */
function buildHourField(startHour: number, endHour: number, hourStep: number): string {
  const wholeDay = startHour === 0 && endHour === LAST_HOUR
  if (wholeDay) return hourStep > 1 ? `*/${hourStep}` : '*'
  if (startHour === endHour) return String(startHour)
  return hourStep > 1 ? `${startHour}-${endHour}/${hourStep}` : `${startHour}-${endHour}`
}

/** 日期部分的 cron 字段：日 周 */
function buildDayFields(state: CronEditorState): [string, string] {
  if (state.repeatType === CronRepeatTypeEnum.NONE) {
    const date = parseDateText(state.oneShotDate)
    return [String(date ? date.getDate() : 1), '?']
  }
  if (state.repeatType === CronRepeatTypeEnum.WEEKLY) {
    return ['?', compressNumbers(state.weekdays)]
  }
  if (state.repeatType === CronRepeatTypeEnum.MONTHLY) {
    const parts = compressNumbers(state.monthDays).split(',').filter(Boolean)
    // Quartz 用 L 表示当月最后一天
    if (state.lastDayOfMonth) parts.push('L')
    return [parts.join(','), '?']
  }
  return ['*', '?']
}

/** 时间部分反解；认不出返回 null */
function parseTimeFields(minuteField: string, hourField: string): Partial<CronEditorState> | null {
  const minute = parseStepField(minuteField, 0, LAST_MINUTE)
  const hour = parseStepField(hourField, 0, LAST_HOUR)
  if (!minute || !hour) return null
  // 每分钟触发表示不了
  if (minute.start === 0 && minute.end === LAST_MINUTE && minute.step === 1) return null

  const startTime = formatTime(hour.start, minute.start)
  const singleMinute = minute.start === minute.end
  if (hour.start === hour.end && singleMinute) {
    return {
      timeMode: CronTimeModeEnum.POINT,
      startTime,
      // 用户从「某个时刻」切到「一段时间内重复」时的结束时刻起点
      endTime: '18:00',
      intervalMinutes: DEFAULT_INTERVAL_MINUTES,
    }
  }
  // 分钟、小时各自带步进的组合（如 0/30 9-17/2）表示不了
  if (minute.step > 1 && hour.step > 1) return null
  if (minute.step > 1) {
    const lastMinute = lastStepValue(minute.start, minute.step, LAST_MINUTE)
    return {
      timeMode: CronTimeModeEnum.RANGE,
      startTime,
      endTime: formatTime(hour.end, lastMinute),
      intervalMinutes: minute.step,
    }
  }
  return {
    timeMode: CronTimeModeEnum.RANGE,
    startTime,
    endTime: formatTime(hour.end, minute.start),
    intervalMinutes: hour.step * MINUTE_PER_HOUR,
  }
}

/** 不重复的日期部分反解（日 + 月 + 年 都定死）；认不出返回 null */
function parseOneShotFields(
  dayOfMonthField: string,
  monthField: string,
  dayOfWeekField: string,
  yearField: string
): Partial<CronEditorState> | null {
  if (dayOfWeekField !== '?') return null
  const day = toNumber(dayOfMonthField, 1, LAST_DAY)
  const month = toNumber(monthField, 1, LAST_MONTH)
  const year = toNumber(yearField, 1970, 9999)
  if (day === null || month === null || year === null) return null
  return {
    repeatType: CronRepeatTypeEnum.NONE,
    oneShotDate: `${year}-${pad2(month)}-${pad2(day)}`,
  }
}

/** 日期部分反解；认不出返回 null */
function parseDayFields(
  dayOfMonthField: string,
  dayOfWeekField: string
): Partial<CronEditorState> | null {
  if (dayOfMonthField === '*' && dayOfWeekField === '?') {
    return {
      repeatType: CronRepeatTypeEnum.DAILY,
      weekdays: [],
      monthDays: [],
      lastDayOfMonth: false,
    }
  }

  if (dayOfMonthField === '?' && dayOfWeekField !== '?') {
    const weekdays = parseNumberField(dayOfWeekField, 1, 7)
    if (!weekdays) return null
    return {
      repeatType: CronRepeatTypeEnum.WEEKLY,
      weekdays,
      monthDays: [],
      lastDayOfMonth: false,
    }
  }

  if (dayOfWeekField === '?' && dayOfMonthField !== '?') {
    const parts = dayOfMonthField.split(',')
    const dayTexts = parts.filter((part) => part !== 'L')
    const monthDays = dayTexts.length ? parseNumberField(dayTexts.join(','), 1, LAST_DAY) : []
    const lastDayOfMonth = parts.length !== dayTexts.length
    if (!monthDays || (!monthDays.length && !lastDayOfMonth)) return null
    return {
      repeatType: CronRepeatTypeEnum.MONTHLY,
      weekdays: [],
      monthDays,
      lastDayOfMonth,
    }
  }

  return null
}

interface StepField {
  start: number
  end: number
  step: number
}

/**
 * 解析带步进的数字字段：
 *   '5' -> 5~5 步进 1；'a-b' -> a~b；'a-b/c' -> a~b 步进 c；'x/y' -> x~上限 步进 y；'* /y' -> 全范围步进 y
 */
function parseStepField(field: string, min: number, max: number): StepField | null {
  const [boundsText, stepText] = field.split('/')
  if (stepText !== undefined && !/^\d+$/.test(stepText)) return null
  const step = stepText === undefined ? 1 : Number(stepText)
  if (step < 1) return null

  if (boundsText === '*') return { start: min, end: max, step }
  const bounds = boundsText.split('-')
  if (bounds.length === 1) {
    const value = toNumber(bounds[0], min, max)
    if (value === null) return null
    return { start: value, end: stepText === undefined ? value : max, step }
  }
  if (bounds.length !== 2) return null

  const start = toNumber(bounds[0], min, max)
  const end = toNumber(bounds[1], min, max)
  if (start === null || end === null || start > end) return null
  return { start, end, step }
}

/** 解析数字枚举字段：'2,4' -> [2,4]；'2-6' -> [2,3,4,5,6]；'2-6/2' -> [2,4,6] */
function parseNumberField(field: string, min: number, max: number): number[] | null {
  const values: number[] = []
  for (const part of field.split(',')) {
    const range = parseStepField(part, min, max)
    if (!range) return null
    for (let value = range.start; value <= range.end; value += range.step) {
      values.push(value)
    }
  }
  return values.length ? values : null
}

/** 重复部分的中文描述 */
function describeRepeat(state: CronEditorState): string {
  if (state.repeatType === CronRepeatTypeEnum.WEEKLY) {
    if (state.weekdays.length === WEEKDAY_ORDER.length) return '每天'
    const text = describeValues(
      state.weekdays,
      WEEKDAY_ORDER,
      (value) => WEEKDAY_LABEL.get(value) ?? String(value)
    )
    return `每周${text}`
  }
  if (state.repeatType === CronRepeatTypeEnum.MONTHLY) {
    const text = describeValues(state.monthDays, MONTH_DAY_ORDER, (value) => `${value} 日`)
    const parts = [text, state.lastDayOfMonth ? '最后一天' : ''].filter(Boolean)
    return `每月 ${parts.join('、')}`
  }
  return '每天'
}

/** 时间部分的中文描述 */
function describeTime(state: CronEditorState): string {
  if (state.timeMode === CronTimeModeEnum.POINT) return state.startTime
  const base = `${state.startTime} ~ ${state.endTime} 之间每 ${describeInterval(state.intervalMinutes)}`
  // 分钟位按间隔取点，跨小时的取值可能越过用户选的结束时间，明说实际触发到哪
  const lastTrigger = lastTriggerTime(state)
  return lastTrigger === state.endTime ? base : `${base}（实际触发到 ${lastTrigger}）`
}

/** yyyy-MM-dd 的中文描述 */
function describeDate(text: string): string {
  const date = parseDateText(text)
  if (!date) return text
  return `${date.getFullYear()}年${date.getMonth() + 1}月${date.getDate()}日`
}

/** 间隔的中文描述 */
function describeInterval(minutes: number): string {
  if (minutes < MINUTE_PER_HOUR) return `${minutes} 分钟`
  if (minutes % MINUTE_PER_HOUR === 0) return `${minutes / MINUTE_PER_HOUR} 小时`
  return `${minutes} 分钟`
}

/** 按 cron 的取点规则算出的最后一个触发时刻：分钟位按间隔取点，整点倍数的按小时步进取点 */
function lastTriggerTime(state: CronEditorState): string {
  const [startHour, startMinute] = toTimeMinutes(state.startTime)
  const [endHour] = toTimeMinutes(state.endTime)
  if (state.intervalMinutes < MINUTE_PER_HOUR) {
    return formatTime(endHour, lastStepValue(startMinute, state.intervalMinutes, LAST_MINUTE))
  }
  const hourStep = state.intervalMinutes / MINUTE_PER_HOUR
  const lastHour = startHour + hourStep * Math.floor((endHour - startHour) / hourStep)
  return formatTime(lastHour, startMinute)
}

/** 按给定顺序列出所选值：一、三、五 */
function describeValues(
  values: number[],
  order: number[],
  labelOf: (value: number) => string
): string {
  return values
    .map((value) => order.indexOf(value))
    .filter((index) => index >= 0)
    .sort((left, right) => left - right)
    .map((index) => labelOf(order[index]))
    .join('、')
}

/** 数字压缩成 cron 字段：1,2,3,5 -> '1-3,5' */
function compressNumbers(values: number[]): string {
  const sorted = [...values].sort((left, right) => left - right)
  return groupConsecutive(sorted)
    .map((group) => {
      if (group.length === 1) return String(group[0])
      return `${group[0]}-${group[group.length - 1]}`
    })
    .join(',')
}

/** 把连续数字分成若干段：1,2,3,5 -> [[1,2,3],[5]] */
function groupConsecutive(values: number[]): number[][] {
  const groups: number[][] = []
  for (const value of values) {
    const lastGroup = groups[groups.length - 1]
    if (lastGroup && value === lastGroup[lastGroup.length - 1] + 1) {
      lastGroup.push(value)
      continue
    }
    groups.push([value])
  }
  return groups
}

/** 从起始值起按步进取到的最后一个不超过上限的值 */
function lastStepValue(start: number, step: number, max: number): number {
  return start + step * Math.floor((max - start) / step)
}

function toNumber(text: string, min: number, max: number): number | null {
  if (!/^\d+$/.test(text)) return null
  const value = Number(text)
  return value >= min && value <= max ? value : null
}

/** 'HH:mm'（浏览器可能给 HH:mm:ss）转成 [时, 分] */
function toTimeMinutes(time: string): [number, number] {
  const [hourText, minuteText] = (time || '').split(':')
  const hour = Number(hourText)
  const minute = Number(minuteText)
  if (!Number.isFinite(hour) || !Number.isFinite(minute)) return [0, 0]
  return [Math.min(Math.max(hour, 0), LAST_HOUR), Math.min(Math.max(minute, 0), LAST_MINUTE)]
}

function formatTime(hour: number, minute: number): string {
  return `${pad2(hour)}:${pad2(minute)}`
}

function pad2(value: number): string {
  return String(value).padStart(2, '0')
}

/** 把 cron 状态里的时间 / 星期 / 日期按两个时区的偏移换算到目标时区 */
function convertCronStateToZone(
  state: CronEditorState,
  fromZone: string,
  toZone: string,
  reference: Date
): CronEditorState {
  // 一次性：直接换算出目标时区的日期与时刻
  if (state.repeatType === CronRepeatTypeEnum.NONE) {
    const instant = wallTimeToInstant(state.oneShotDate, state.startTime, fromZone)
    if (!instant) return state
    const local = formatInstantInZone(instant, toZone)
    return { ...state, oneShotDate: local.date, startTime: local.time }
  }

  const offsetMinutes =
    zoneOffsetMinutes(toZone, reference) - zoneOffsetMinutes(fromZone, reference)
  const start = shiftTime(state.startTime, offsetMinutes)
  const end =
    state.timeMode === CronTimeModeEnum.RANGE
      ? shiftTime(state.endTime, offsetMinutes).time
      : state.endTime
  const dayDelta = start.dayDelta

  // 时间跨过午夜时，星期 / 每月日期要跟着平移
  let weekdays = state.weekdays
  if (state.repeatType === CronRepeatTypeEnum.WEEKLY && dayDelta !== 0) {
    weekdays = state.weekdays.map((day) => shiftWeekday(day, dayDelta))
  }

  let monthDays = state.monthDays
  let lastDayOfMonth = state.lastDayOfMonth
  if (state.repeatType === CronRepeatTypeEnum.MONTHLY && dayDelta !== 0) {
    const mapped = state.monthDays.map((day) => mapMonthDay(day, dayDelta, reference, fromZone))
    monthDays = [...new Set(mapped.flatMap((item) => (item.day === null ? [] : [item.day])))]
    lastDayOfMonth = lastDayOfMonth || mapped.some((item) => item.lastDay)
    // 最后一天整体后移：+1 = 下月 1 日，+2 = 下月 2 日；负数无法用固定日表达，保持最后一天
    if (state.lastDayOfMonth && dayDelta > 0) {
      monthDays = [...new Set([...monthDays, dayDelta])]
      lastDayOfMonth = false
    }
    monthDays.sort((left, right) => left - right)
  }

  return {
    ...state,
    startTime: start.time,
    endTime: end,
    weekdays,
    monthDays,
    lastDayOfMonth,
  }
}

/** 按分钟偏移平移 HH:mm；返回平移后是否跨天（-1 = 前一天） */
function shiftTime(time: string, offsetMinutes: number): { time: string; dayDelta: number } {
  const [hour, minute] = toTimeMinutes(time)
  const dayMinutes = MINUTE_PER_HOUR * 24
  const total = hour * MINUTE_PER_HOUR + minute + offsetMinutes
  const dayDelta = Math.floor(total / dayMinutes)
  const normalized = ((total % dayMinutes) + dayMinutes) % dayMinutes
  return {
    time: formatTime(Math.floor(normalized / MINUTE_PER_HOUR), normalized % MINUTE_PER_HOUR),
    dayDelta,
  }
}

/** Quartz 星期（1=周日 … 7=周六）平移若干天 */
function shiftWeekday(day: number, dayDelta: number): number {
  const index = day === 1 ? 0 : day - 1
  const shifted = (((index + dayDelta) % 7) + 7) % 7
  return shifted === 0 ? 1 : shifted + 1
}

/** 每月日期平移若干天；跨月时 1 号向前变成「最后一天」，月底向后变成下月 1 号 */
function mapMonthDay(
  day: number,
  dayDelta: number,
  reference: Date,
  zone: string
): { day: number | null; lastDay: boolean } {
  const { year, month } = zonedYearMonth(reference, zone)
  const daysInMonth = new Date(Date.UTC(year, month, 0)).getUTCDate()
  const shifted = day + dayDelta
  if (shifted < 1) {
    return { day: null, lastDay: true }
  }
  if (shifted > daysInMonth) {
    return { day: shifted - daysInMonth, lastDay: false }
  }
  return { day: shifted, lastDay: false }
}

/** 日期在指定时区的年 / 月（1-12） */
function zonedYearMonth(date: Date, zone: string): { year: number; month: number } {
  const parts = zoneParts(date, zone)
  return { year: Number(parts.get('year')), month: Number(parts.get('month')) }
}

/** 把绝对时刻格式化成指定时区的 yyyy-MM-dd / HH:mm */
function formatInstantInZone(date: Date, zone: string): { date: string; time: string } {
  const parts = zoneParts(date, zone)
  return {
    date: `${parts.get('year')}-${parts.get('month')}-${parts.get('day')}`,
    time: `${parts.get('hour')}:${parts.get('minute')}`,
  }
}

/** 指定时区在某一时刻的 UTC 偏移（分钟，向东为正） */
function zoneOffsetMinutes(zone: string, date: Date): number {
  const parts = zoneParts(date, zone)
  const asUTC = Date.UTC(
    Number(parts.get('year')),
    Number(parts.get('month')) - 1,
    Number(parts.get('day')),
    Number(parts.get('hour')),
    Number(parts.get('minute')),
    Number(parts.get('second'))
  )
  return Math.round((asUTC - date.getTime()) / 60000)
}

/** 时区里的日期时间字段（year/month/day/hour/minute/second） */
function zoneParts(date: Date, zone: string): Map<string, string> {
  const parts = new Intl.DateTimeFormat('en-US', {
    timeZone: zone,
    hourCycle: 'h23',
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit',
    second: '2-digit',
  }).formatToParts(date)
  return new Map(parts.map((part) => [part.type, part.value]))
}

/** 指定时区的墙上时间（yyyy-MM-dd HH:mm）转成绝对时刻 */
function wallTimeToInstant(dateText: string, timeText: string, zone: string): Date | null {
  const date = parseDateText(dateText)
  if (!date) return null
  const [hour, minute] = toTimeMinutes(timeText)
  const wallUTC = Date.UTC(date.getFullYear(), date.getMonth(), date.getDate(), hour, minute)
  // 用第一次偏移量试算后再校正一次，覆盖夏令时切换边界
  const firstGuess = wallUTC - zoneOffsetMinutes(zone, new Date(wallUTC)) * 60000
  return new Date(wallUTC - zoneOffsetMinutes(zone, new Date(firstGuess)) * 60000)
}
