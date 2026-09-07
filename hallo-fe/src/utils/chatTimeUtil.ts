/**
 * 聊天时间格式化工具
 *
 * 后端统一返回 epoch 毫秒（数字时间戳），服务器时区为 Asia/Shanghai（UTC+8）。
 *
 * 显示策略：
 * - 纯数学从 epoch 提取时间
 * - 取用户电脑时区的完整偏移量，精确转换为用户本地时间
 * - 「今天/昨天/星期X」判断基于用户本地日期
 */
const WEEK_DAYS = ['日', '一', '二', '三', '四', '五', '六']
const MS_PER_DAY = 86_400_000
const MS_PER_MINUTE = 60_000

/** 1970-01-01 是星期四（用于计算星期几） */
const EPOCH_DAY_OF_WEEK = 4

/** 获取用户电脑时区的完整偏移量（毫秒，向东为正。如 UTC+8 → 28800000，UTC+5:30 → 19800000） */
function getUserTzOffsetMs(): number {
  return -new Date().getTimezoneOffset() * MS_PER_MINUTE
}

/** 格式化消息时间戳为显示文本（withSeconds 时精确到秒） */
export function formatMessageTime(epochMs: number, withSeconds = false): string {
  if (!epochMs || epochMs <= 0) return ''

  const tzOffsetMs = getUserTzOffsetMs()

  // 纯数学提取 HH:mm[:ss]：epoch 加完整时区偏移后取时/分/秒
  const localTotalMinutes = Math.floor(epochMs / MS_PER_MINUTE) + Math.floor(tzOffsetMs / MS_PER_MINUTE)
  const hours = ((Math.floor(localTotalMinutes / 60) % 24) + 24) % 24
  const minutes = ((localTotalMinutes % 60) + 60) % 60
  const seconds = ((Math.floor(epochMs / 1000) % 60) + 60) % 60
  const hhmm = `${String(hours).padStart(2, '0')}:${String(minutes).padStart(2, '0')}`
  const timeStr = withSeconds ? `${hhmm}:${String(seconds).padStart(2, '0')}` : hhmm

  // 日期对比（基于完整时区偏移后的「天数编号」）
  const msgDate = Math.floor((epochMs + tzOffsetMs) / MS_PER_DAY)
  const nowDate = Math.floor((Date.now() + tzOffsetMs) / MS_PER_DAY)
  const diffDays = nowDate - msgDate

  if (diffDays === 0) return timeStr
  if (diffDays === 1) return `昨天 ${timeStr}`

  const msgDayOfWeek = (msgDate + EPOCH_DAY_OF_WEEK) % 7
  const nowDayOfWeek = (nowDate + EPOCH_DAY_OF_WEEK) % 7
  const daysSinceMonday = nowDayOfWeek === 0 ? 6 : nowDayOfWeek - 1
  if (diffDays <= daysSinceMonday) {
    return `星期${WEEK_DAYS[msgDayOfWeek]} ${timeStr}`
  }

  // 月/日（跨年时才补年份）：用调整后的时间戳取 UTC 字段（等价于用户时区的日期）
  const d = new Date(epochMs + tzOffsetMs)
  const year = d.getUTCFullYear()
  const currentYear = new Date(Date.now() + tzOffsetMs).getUTCFullYear()
  const dateStr =
    year === currentYear
      ? `${d.getUTCMonth() + 1}/${d.getUTCDate()}`
      : `${year}/${d.getUTCMonth() + 1}/${d.getUTCDate()}`
  return `${dateStr} ${timeStr}`
}

/** 群聊「今天/昨天/星期X」的判断指标（返回 date-only epoch ms 便于分组） */
export function toDayEpoch(epochMs: number): number {
  if (!epochMs || epochMs <= 0) return 0
  const tzOffsetMs = getUserTzOffsetMs()
  const date = Math.floor((epochMs + tzOffsetMs) / MS_PER_DAY)
  return date * MS_PER_DAY - tzOffsetMs
}
