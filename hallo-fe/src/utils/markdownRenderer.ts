import DOMPurify from 'dompurify'
import hljs from 'highlight.js'
import { marked, type RendererObject, type Tokens } from 'marked'

/**
 * Markdown 渲染工具：marked + highlight.js + DOMPurify。
 *
 */
let languagesReady: Promise<void> | null = null

/** 异步注册 highlight.js 语言：仅加载实际需要的语言包，避免全量导入（~1.5 MB） */
async function ensureLanguagesReady() {
  if (languagesReady) return languagesReady
  languagesReady = (async () => {
    const langs = await Promise.all([
      import('highlight.js/lib/languages/javascript'),
      import('highlight.js/lib/languages/typescript'),
      import('highlight.js/lib/languages/python'),
      import('highlight.js/lib/languages/java'),
      import('highlight.js/lib/languages/sql'),
      import('highlight.js/lib/languages/xml'),
      import('highlight.js/lib/languages/css'),
      import('highlight.js/lib/languages/json'),
      import('highlight.js/lib/languages/bash'),
      import('highlight.js/lib/languages/yaml'),
      import('highlight.js/lib/languages/markdown'),
      import('highlight.js/lib/languages/go'),
      import('highlight.js/lib/languages/rust'),
      import('highlight.js/lib/languages/ini'),
      import('highlight.js/lib/languages/c'),
      import('highlight.js/lib/languages/cpp'),
      import('highlight.js/lib/languages/csharp'),
      import('highlight.js/lib/languages/properties'),
    ])
    for (const m of langs) hljs.registerLanguage(m.default.name, m.default)
  })()
  return languagesReady
}

/** 转义用户可见文本中的 HTML 特殊字符（语言标签/无高亮代码正文） */
const escapeHtml = (value: string) =>
  value.replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;').replace(/"/g, '&quot;')

/**
 * 围栏代码块 → 圆角容器 + 顶栏（语言标签 + 复制触发器）+ 高亮正文。
 * 复制按钮为 span（避开 button 等表单元素，DOMpurify 白名单更稳），交互靠消息组件
 * 在容器上做事件委托（见 MessageSegmentRenderer.onMarkdownClick）。
 */
function renderCodeBlockHtml(lang: string | undefined, bodyHtml: string): string {
  const langLabel = lang ? `<span class="markdown-code-lang">${escapeHtml(lang)}</span>` : ''
  const copy = '<span class="markdown-code-copy" data-md-copy>复制</span>'
  return (
    `<div class="markdown-code-wrap">` +
    `<div class="markdown-code-header">${langLabel}${copy}</div>` +
    `<pre class="markdown-code-block"><code>${bodyHtml}</code></pre>` +
    `</div>\n`
  )
}

// 自定义 renderer：代码块走 highlight.js + 顶栏，链接新窗口打开，其余走默认渲染
const renderer: RendererObject = {
  link({ href, title, text }: Tokens.Link) {
    // 注：/file/ 系统文件链接已不在渲染端生成卡片 —— 气泡在显示层拆成独立 FILE 段渲染
    const attrs = `href="${href}" target="_blank" rel="noopener noreferrer" tabindex="-1"`
    return title ? `<a ${attrs} title="${title}">${text}</a>` : `<a ${attrs}>${text}</a>`
  },
  code({ text, lang, escaped }: Tokens.Code) {
    const info = (lang ?? '').trim()
    const language = info.split(/\s+/)[0]
    let body: string
    if (escaped) {
      // marked 已代为转义，原样放入
      body = text
    } else if (language && hljs.getLanguage(language)) {
      try {
        body = hljs.highlight(text, { language, ignoreIllegals: true }).value
      } catch {
        body = escapeHtml(text)
      }
    } else {
      body = escapeHtml(text)
    }
    return renderCodeBlockHtml(info, body)
  },
}

// 仅自定义代码块渲染，其余默认；breaks:true：单个换行映射为 <br>（编辑器 hardBreak → \n 的行为得以还原）
marked.use({ renderer })
marked.setOptions({ breaks: true, gfm: true })

/**
 * 把 ++underline++ 方言映射为 <u>。逐行处理：跳过代码围栏（``` / ~~~）整段，
 * 行内反引号片段按原样保留（其中的 ++ 不转换），避免 AI 文本里代码的字面 ++ 被误当下划线。
 * 注意：跨行的 ++ 不识别（下划线通常单行），编辑器产生的跨行下划线会退化为普通文本，可接受。
 */
function convertUnderlineSyntax(source: string): string {
  const lines: string[] = []
  let inFence = false
  for (const line of source.split('\n')) {
    // 围栏以 ``` / ~~~ 起始（可带语言后缀）；开闭各切换一次
    if (/^\s*(`{3,}|~{3,})/.test(line)) {
      lines.push(line)
      inFence = !inFence
      continue
    }
    lines.push(inFence ? line : convertUnderlineInLine(line))
  }
  return lines.join('\n')
}

/** 单行内的 ++text++ → <u>text</u>：先拆出反引号代码片段，只处理片段之外的部分 */
function convertUnderlineInLine(line: string): string {
  let out = ''
  let cursor = 0
  while (cursor < line.length) {
    const tick = line.indexOf('`', cursor)
    if (tick === -1) {
      out += replaceUnderline(line.slice(cursor))
      break
    }
    out += replaceUnderline(line.slice(cursor, tick))
    const close = line.indexOf('`', tick + 1)
    if (close === -1) {
      // 未闭合反引号：按普通文本处理
      out += line.slice(tick)
      break
    }
    out += line.slice(tick, close + 1)
    cursor = close + 1
  }
  return out
}

function replaceUnderline(part: string): string {
  return part.replace(/\+\+([\s\S]+?)\+\+/g, (_m, inner: string) => `<u>${inner}</u>`)
}

/** 消毒：默认白名单 + 显式放行 <u>（下划线映射产物）与 tabindex/target。
 *  target 不在 DOMPurify 默认允许属性里（会被剥掉），放行后链接的 target="_blank" 才能保留，
 *  气泡链接点击才会新开标签页（rel="noopener noreferrer" 由 renderer 生成、默认即放行）。
 *  ALLOWED_URI_REGEXP：默认正则不识别应用内 hallo:// 协议（href 会被整体剥掉，
 *  催办消息「去签到」链接点击失效），把 hallo 加入 scheme 白名单。 */
function sanitizeHtml(html: string): string {
  return DOMPurify.sanitize(html, {
    ADD_TAGS: ['u'],
    ADD_ATTR: ['target', 'tabindex'],
    ALLOWED_URI_REGEXP:
      /^(?:(?:(?:f|ht)tps?|mailto|tel|callto|cid|xmpp|hallo):|[^a-z]|[a-z+.-]+(?:[^a-z+.\-:]|$))/i,
  })
}

function wrapTables(html: string): string {
  const template = document.createElement('template')
  template.innerHTML = html
  template.content.querySelectorAll('table').forEach((table) => {
    const wrapper = document.createElement('div')
    wrapper.className = 'markdown-table-wrap h-scrollbar'
    table.before(wrapper)
    wrapper.appendChild(table)
  })
  return template.innerHTML
}

/**
 * 渲染 Markdown 文本为 HTML（已消毒）。
 * 调用前会自动初始化 highlight.js 语言列表（异步），但渲染本身是同步的。
 */
export function renderMarkdown(source: string): string {
  ensureLanguagesReady()
  const html = marked.parse(convertUnderlineSyntax(source), { async: false }) as string
  return wrapTables(sanitizeHtml(html))
}

export interface MarkdownRenderInfo {
  /** true = 整段恰好是一个段落（可安全作为行内片段展开，与图片/@ 流式同排） */
  inline: boolean
  /** 已消毒 HTML：inline 时已去掉外层 <p>，可直接放进行内容器 */
  html: string
}

// 渲染结果缓存：同一段 markdown 在多次渲染（消息列表重复 patch、滚动）间复用，避免重复解析
const infoCache = new Map<string, MarkdownRenderInfo>()
const INFO_CACHE_LIMIT = 500

/**
 * 整段渲染，并给出 inline/block 判定。
 * - inline：渲染结果恰好是单个 <p>（人类消息的文本流），去掉 <p> 供行内排布；
 * - block：含标题/列表/表格/代码围栏/多段落（AI 整条富文本），整段返回。
 */
export function renderMarkdownInfo(source: string): MarkdownRenderInfo {
  const cached = infoCache.get(source)
  if (cached) return cached
  const html = renderMarkdown(source)
  const trimmed = html.trim()
  const isSingleParagraph =
    trimmed.startsWith('<p>') &&
    trimmed.endsWith('</p>') &&
    (trimmed.match(/<\/?p[\s>]/g) ?? []).length === 2
  const info: MarkdownRenderInfo = isSingleParagraph
    ? { inline: true, html: trimmed.slice(3, trimmed.length - 4) }
    : { inline: false, html }
  if (infoCache.size >= INFO_CACHE_LIMIT) {
    const firstKey = infoCache.keys().next().value as string
    infoCache.delete(firstKey)
  }
  infoCache.set(source, info)
  return info
}

/** 渲染成纯文本（撤回重编辑回填等用）：剥离全部 markdown 标记（图片不产出文本） */
export function renderMarkdownToPlainText(source: string): string {
  const el = document.createElement('div')
  // 系统文件链接整个剥掉：文件名不是正文语义（纯文件 md 消息由此判为无文本，供标题识别 [文件]）
  el.innerHTML = renderMarkdown(source)
  // 代码块顶栏的「复制」等交互文案不属于消息内容，先剥离再取纯文本
  el.querySelectorAll('.markdown-code-header').forEach((n) => n.remove())
  return (el.textContent || '').trim()
}

/** 纯文本化时按块级处理的标签：元素前后需要断行 */
const BLOCK_TAGS = new Set([
  'ADDRESS',
  'ARTICLE',
  'ASIDE',
  'BLOCKQUOTE',
  'DD',
  'DIV',
  'DL',
  'DT',
  'FIELDSET',
  'FIGCAPTION',
  'FIGURE',
  'FOOTER',
  'FORM',
  'H1',
  'H2',
  'H3',
  'H4',
  'H5',
  'H6',
  'HEADER',
  'HR',
  'LI',
  'MAIN',
  'NAV',
  'OL',
  'P',
  'PRE',
  'SECTION',
  'TABLE',
  'TBODY',
  'TD',
  'TFOOT',
  'TH',
  'THEAD',
  'TR',
  'UL',
])

/** DOM 节点 → 纯文本：`<br>` 与块级元素边界都转成换行（对应渲染时的 breaks:true） */
function htmlToPlainText(node: Node): string {
  if (node.nodeType === Node.TEXT_NODE) return node.textContent ?? ''
  if (node.nodeName === 'BR') return '\n'
  const text = Array.from(node.childNodes, htmlToPlainText).join('')
  return BLOCK_TAGS.has(node.nodeName) ? `\n${text}\n` : text
}

/**
 * 渲染成保留换行的纯文本（引用摘要用）：软换行（单个 \n → <br>）与块级边界都保留为换行，
 * 连续空行压成一个，图片不产出文本。
 */
export function renderMarkdownToPlainTextWithBreaks(source: string): string {
  const el = document.createElement('div')
  el.innerHTML = renderMarkdown(source)
  el.querySelectorAll('.markdown-code-header').forEach((n) => n.remove())
  return htmlToPlainText(el)
    .replace(/[ \t]+\n/g, '\n')
    .replace(/\n{2,}/g, '\n')
    .trim()
}
