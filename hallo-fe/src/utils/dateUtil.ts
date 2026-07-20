export function formatDate(date: string | Date, strFormat: string): string {
  let dateObj = date || new Date()

  if (typeof dateObj === 'string') {
    dateObj = new Date(dateObj)
  }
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
