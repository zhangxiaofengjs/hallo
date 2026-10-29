/**
 * 颜色计算工具：WCAG 亮度 / 对比率，以及暗色模式的主题强调色提亮。
 * 全部是纯函数，不依赖 Vuetify 或任何 store。
 */

/** sRGB 单通道线性化（WCAG 相对亮度计算用）。 */
function linearizeChannel(c: number): number {
  const s = c / 255
  return s <= 0.04045 ? s / 12.92 : ((s + 0.055) / 1.055) ** 2.4
}

/** WCAG 相对亮度（0~1，按 D65 系数加权线性 RGB）。 */
function relativeLuminance(hex: string): number {
  const r = linearizeChannel(parseInt(hex.slice(1, 3), 16))
  const g = linearizeChannel(parseInt(hex.slice(3, 5), 16))
  const b = linearizeChannel(parseInt(hex.slice(5, 7), 16))
  return 0.2126 * r + 0.7152 * g + 0.0722 * b
}

/** WCAG 对比率（1~21），越大约可读性越好。 */
function contrastRatio(hexA: string, hexB: string): number {
  const la = relativeLuminance(hexA)
  const lb = relativeLuminance(hexB)
  const [hi, lo] = la >= lb ? [la, lb] : [lb, la]
  return (hi + 0.05) / (lo + 0.05)
}

/**
 * 按 WCAG 对比率取可读的反色文字（浅底黑字 / 深底白字），供纯色面板底文本使用。
 * 黑/白两色分别与底色算对比率、取更高者，即二选一下的最高对比。
 */
export function getContrastText(hex: string): string {
  return contrastRatio(hex, '#ffffff') >= contrastRatio(hex, '#212121')
    ? '#ffffff'
    : '#212121'
}

/** 暗色模式下深色主题的提亮目标亮度（约 0.2，对近黑 #121212 底约 4.5:1，见 deriveDarkAccent）。 */
const DARK_ACCENT_LUMINANCE = 0.2

/** sRGB 单通道线性值编码回 8bit。 */
function delinearizeChannel(lin: number): number {
  const s = lin <= 0.0031308 ? lin * 12.92 : 1.055 * lin ** (1 / 2.4) - 0.055
  return Math.round(Math.min(255, Math.max(0, s * 255)))
}

/**
 * 暗色模式用的主题强调色：主题色太深（玄色/胭脂等接近黑）时在近黑面板上不可见，
 * 于是在线性空间内向白色提亮到 DARK_ACCENT_LUMINANCE，让深色主题在黑天模式下的
 * 链接/@提及/图标/按钮等强调元素可读。本身够亮的主题色原样返回。
 */
export function deriveDarkAccent(hex: string): string {
  const L = relativeLuminance(hex)
  if (L >= DARK_ACCENT_LUMINANCE) return hex
  const t = (DARK_ACCENT_LUMINANCE - L) / (1 - L)
  const chan = (lin: number) => delinearizeChannel(lin * (1 - t) + t)
  const p = (n: number) => n.toString(16).padStart(2, '0')
  const r = chan(linearizeChannel(parseInt(hex.slice(1, 3), 16)))
  const g = chan(linearizeChannel(parseInt(hex.slice(3, 5), 16)))
  const b = chan(linearizeChannel(parseInt(hex.slice(5, 7), 16)))
  return `#${p(r)}${p(g)}${p(b)}`
}
