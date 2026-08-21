/**
 * 头像文件 → Vite 解析后的真实 URL。
 * 同时打包 png / jpg
 */
const avatarModules: Record<string, string> = import.meta.glob('../assets/avatars/*.{png,jpg}', {
  eager: true,
  import: 'default',
})

/**
 * 默认头像文件名列表（仅 png，如 ["01.png", "02.png", ...]）。
 * 只把 png 作为可选系统头像，jpg 不展示在选择头像的页面上
 */
export const defaultAvatarFiles: string[] = Object.keys(avatarModules)
  .map((key) => key.substring(key.lastIndexOf('/') + 1))
  .filter((name) => name.toLowerCase().endsWith('.png'))
  .sort()

/**
 * 根据头像值解析可渲染的 URL：
 * - undefined/null → undefined（组件使用 fallback 首字母+颜色）
 * - 以 http:// 或 https:// 开头 → 原样返回（外部 URL）
 * - 以 "/" 开头 → 原样返回（自定义上传的头像，如 /file/xxx/uuid.png）
 * - 纯文件名（如 "01.png"、"hallobot.jpg"）→ 从 avatarModules 取 Vite 解析后的资源 URL
 */
export function resolveAvatarUrl(avatar?: string): string | undefined {
  if (!avatar) {
    return undefined
  }

  // 完整 URL 或绝对路径
  if (avatar.startsWith('http') || avatar.startsWith('/')) {
    return avatar
  }

  // 默认头像文件名 → 本地资源（根据文件名匹配，而非硬编码路径）
  const key = Object.keys(avatarModules).find((k) => k.endsWith(`/${avatar}`))
  return key ? avatarModules[key] : undefined
}
