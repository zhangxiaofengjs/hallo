import hljs from 'highlight.js'
import { marked, type RendererObject, type Tokens } from 'marked'

/**
 * Markdown 渲染工具：marked + highlight.js。
 *
 * 在首次调用前异步注册常用语言到 highlight.js。
 * 未注册的语言会 fallback 到纯文本，不影响渲染。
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

// 自定义 renderer：代码块走 highlight.js，链接新窗口打开，其余走默认渲染
const renderer: RendererObject = {
  link({ href, title, text }: Tokens.Link) {
    const attrs = `href="${href}" target="_blank" rel="noopener noreferrer"`
    return title ? `<a ${attrs} title="${title}">${text}</a>` : `<a ${attrs}>${text}</a>`
  },
  code({ text, lang, escaped }: Tokens.Code) {
    if (escaped || !lang) {
      return `<pre class="markdown-code-block"><code>${text}</code></pre>\n`
    }
    try {
      const result = hljs.highlight(text, { language: lang, ignoreIllegals: true })
      return `<pre class="markdown-code-block"><code class="hljs language-${lang}">${result.value}</code></pre>\n`
    } catch {
      return `<pre class="markdown-code-block"><code class="hljs">${text}</code></pre>\n`
    }
  },
}

// 仅自定义代码块渲染，其余默认；breaks:false 为标准 CommonMark 行为（单个换行不换行）
marked.use({ renderer })
marked.setOptions({ breaks: true, gfm: true })

/**
 * 渲染 Markdown 文本为 HTML。
 * 调用前会自动初始化 highlight.js 语言列表（异步），但渲染本身是同步的。
 */
export function renderMarkdown(source: string): string {
  ensureLanguagesReady()
  return marked.parse(source, { async: false }) as string
}
