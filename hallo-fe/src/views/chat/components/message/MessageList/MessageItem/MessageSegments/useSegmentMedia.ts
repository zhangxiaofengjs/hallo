/**
 * 段内图片的加载/失败处理（结构化图片与 markdown 内嵌图共用）。
 * 失败时把 <img> 换成固定尺寸占位——原生破图图标/alt 排版易错位。
 * 尺寸变化由消息列表的 ResizeObserver 统一跟随，这里不再回调控件滚动。
 */
export function useSegmentMedia() {
  const handleImgError = (e: Event) => {
    const target = e.target as HTMLElement | null
    if (!target || target.tagName !== 'IMG') return
    const img = target as HTMLImageElement
    if (img.dataset.broken !== '1') {
      img.dataset.broken = '1'
      const holder = document.createElement('span')
      holder.className = 'message-md-broken-image'
      holder.textContent = img.getAttribute('alt')?.trim() || '图片已失效'
      img.replaceWith(holder)
    }
  }

  return { handleImgError }
}
