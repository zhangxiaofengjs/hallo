import { PasteRule } from '@tiptap/core'
import { Link } from '@tiptap/extension-link'
import { find } from 'linkifyjs'

/**
 * 链接扩展（在 @tiptap/extension-link 的 Link 基础上，只替换默认的"粘贴纯文本 URL → 自动加链接"规则）。
 *
 *
 * 修法：匹配范围里只要已存在 link mark（来自 HTML `<a>` 的解析），说明源内容已带正确的链接样式，
 * 直接跳过、不再重新自动加链接；真正没有 link mark 的纯文本 URL（如从纯文本来源粘贴）才加。
 * 依据的是源内容的标记结构而非字符类型，所以正文是中文还是 ASCII 都同样正确。
 */
export const LinkWithPasteRespect = Link.extend({
  addPasteRules() {
    const { protocols, defaultProtocol } = this.options

    // 与默认 findPlainUrls 一致：linkify 找 URL + isAllowedUri/shouldAutoLink 过滤
    const findPlainUrls = (text: string) => {
      const foundLinks: Array<{ text: string; data: { href: string }; index: number }> = []
      if (!text) return foundLinks
      const links = find(text).filter(
        (item) =>
          item.isLink &&
          this.options.isAllowedUri(item.value, {
            defaultValidate: () => true,
            protocols,
            defaultProtocol,
          }),
      )
      for (const link of links) {
        if (!this.options.shouldAutoLink(link.value)) continue
        foundLinks.push({ text: link.value, data: { href: link.href }, index: link.start })
      }
      return foundLinks
    }

    return [
      new PasteRule({
        find: findPlainUrls,
        handler: ({ state, range, match }) => {
          const href = match.data?.href
          if (!href) return
          // 范围内已存在 link mark（HTML <a> 解析所得）→ 源样式已正确，跳过自动加链接。
          // 注意不能返回 null：run2 会把任一 handler 返回 null 视作整批粘贴规则失败并丢弃；
          // 直接 return（void）即可，非 null 即视为成功。
          let alreadyLinked = false
          state.doc.nodesBetween(range.from, range.to, (node) => {
            if (alreadyLinked) return false
            if (node.isText && node.marks.some((m) => m.type === this.type)) {
              alreadyLinked = true
              return false
            }
            return undefined
          })
          if (alreadyLinked) return
          state.tr.addMark(range.from, range.to, this.type.create({ href }))
        },
      }),
    ]
  },
})
