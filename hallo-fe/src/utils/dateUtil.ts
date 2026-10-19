/** 客户端 IANA 时区（如 Asia/Tokyo）：计划任务的时刻按创建者所在时区解释 */
export function clientTimeZone(): string {
  return Intl.DateTimeFormat().resolvedOptions().timeZone || 'Asia/Shanghai'
}

// 常见时区的口语化名称；未列到的用 Intl 中文全称兜底（如「日本标准时间」）
const TIME_ZONE_LABELS: Record<string, string> = {
  'Asia/Shanghai': '北京时间',
  'Asia/Chongqing': '北京时间',
  'Asia/Harbin': '北京时间',
  'Asia/Urumqi': '乌鲁木齐时间',
  'Asia/Hong_Kong': '香港时间',
  'Asia/Macau': '澳门时间',
  'Asia/Taipei': '台北时间',
  'Asia/Tokyo': '日本时间',
  'Asia/Seoul': '韩国时间',
  'Asia/Singapore': '新加坡时间',
  'Asia/Bangkok': '曼谷时间',
  'Asia/Kolkata': '印度时间',
  'Asia/Dubai': '迪拜时间',
  'Europe/London': '伦敦时间',
  'Europe/Paris': '巴黎时间',
  'Europe/Berlin': '柏林时间',
  'Europe/Moscow': '莫斯科时间',
  'America/New_York': '纽约时间',
  'America/Chicago': '芝加哥时间',
  'America/Denver': '丹佛时间',
  'America/Los_Angeles': '洛杉矶时间',
  'America/Sao_Paulo': '圣保罗时间',
  'Australia/Sydney': '悉尼时间',
  'Australia/Perth': '珀斯时间',
  'Pacific/Auckland': '奥克兰时间',
  UTC: 'UTC',
  'Etc/UTC': 'UTC',
}

/** 时区的口语化名称（如 Asia/Shanghai → 北京时间）；无效时区原样返回 */
export function timeZoneLabel(timeZone?: string | null): string {
  const zone = timeZone || clientTimeZone()
  const label = TIME_ZONE_LABELS[zone]
  if (label) return label
  try {
    const parts = new Intl.DateTimeFormat('zh-CN', {
      timeZone: zone,
      timeZoneName: 'long',
    }).formatToParts(new Date())
    return parts.find((part) => part.type === 'timeZoneName')?.value || zone
  } catch {
    return zone
  }
}

/** 'yyyy-MM-dd' 转成本地零点的 Date；不合法（含不存在的日期）返回 null */
export function parseDateText(text: string): Date | null {
  const match = /^(\d{4})-(\d{2})-(\d{2})$/.exec((text || '').trim())
  if (!match) return null
  const year = Number(match[1])
  const month = Number(match[2])
  const day = Number(match[3])
  if (month < 1 || month > 12 || day < 1 || day > 31) return null
  const date = new Date(year, month - 1, day)
  return date.getMonth() === month - 1 && date.getDate() === day ? date : null
}

export function formatDate(
  date: string | Date | number | null | undefined,
  strFormat: string
): string {
  if (date === null || date === undefined) return ''
  if (typeof date === 'string' && date.trim() === '') return ''

  // 兼容后端返回的 long（epoch 毫秒）：调用方不用再自己 new Date()
  const dateObj =
    typeof date === 'number' ? new Date(date) : typeof date === 'string' ? new Date(date) : date
  if (Number.isNaN(dateObj.getTime())) return ''

  let strDate = strFormat || 'yyyyMMdd'

  // 年份
  const year = dateObj.getFullYear()
  strDate = strDate.replace(/yyyy/g, String(year))
  strDate = strDate.replace(/yy/g, String(year).substring(2))

  // 月份
  const month = String(dateObj.getMonth() + 1)
  strDate = strDate.replace(/MM/g, month.padStart(2, '0'))
  strDate = strDate.replace(/M/g, month)

  // 日期
  const day = String(dateObj.getDate())
  strDate = strDate.replace(/dd/g, day.padStart(2, '0'))
  strDate = strDate.replace(/d/g, day)

  // 小时
  const hour = String(dateObj.getHours())
  strDate = strDate.replace(/HH/g, hour.padStart(2, '0'))
  strDate = strDate.replace(/H/g, hour)

  // 分钟
  const min = String(dateObj.getMinutes())
  strDate = strDate.replace(/mm/g, min.padStart(2, '0'))
  strDate = strDate.replace(/m/g, min)

  // 秒
  const sec = String(dateObj.getSeconds())
  strDate = strDate.replace(/ss/g, sec.padStart(2, '0'))
  strDate = strDate.replace(/s/g, sec)

  return strDate
}

export function today(strFormat: string): string {
  if (strFormat != undefined) {
    return formatDate(new Date(), strFormat)
  } else {
    return formatDate(new Date(), 'yyyy-MM-dd')
  }
}
