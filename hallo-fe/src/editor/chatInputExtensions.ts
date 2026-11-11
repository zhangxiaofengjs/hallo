import { InlineFile } from '@/editor/extensions/inlineFileExtension'
import { InlineImage } from '@/editor/extensions/inlineImageExtension'
import { LinkWithPasteRespect } from '@/editor/extensions/linkWithPasteRespect'
import { MessageQuote } from '@/editor/extensions/messageQuoteExtension'
import type { User } from '@/types/user'
import { MENTION_ALL_ID, MENTION_ALL_TEXT } from '@/utils/mentionUtil'
import { Extension, markInputRule } from '@tiptap/core'
import CharacterCount from '@tiptap/extension-character-count'
import Mention from '@tiptap/extension-mention'
import Placeholder from '@tiptap/extension-placeholder'
import Strike from '@tiptap/extension-strike'
import { TableKit } from '@tiptap/extension-table'
import { Markdown } from '@tiptap/markdown'
import StarterKit from '@tiptap/starter-kit'
import type { Ref } from 'vue'

export const MAX_TEXT_LENGTH = 5000
export const TEXT_FILE_HINT_LENGTH = 1000

export interface MentionListItem {
  id: string
  label?: string
  nickname: string
  account?: string
  avatar?: string
  uid?: string
  mentionAll?: boolean
}

/** TipTap mention suggestion 回调里本组件实际使用的字段 */
export interface MentionSuggestionProps {
  command: (item: MentionListItem) => void
  range: { from: number; to: number }
  query: string
}

interface CreateChatInputExtensionsOptions {
  mentionUsers: Ref<User[]>
  loginUser: Ref<User | undefined>
  placeholder?: string
  getMentionItems: (query: string) => MentionListItem[]
  onMentionQuery: (query: string) => void
  onMentionStart: (props: MentionSuggestionProps) => void
  onMentionUpdate: (props: MentionSuggestionProps) => void
  onMentionExit: () => void
}

const InlineMarkInputRules = Extension.create({
  name: 'inlineMarkInputRules',
  addInputRules() {
    return [
      markInputRule({
        find: /(\*\*(?!\s+\*\*)((?:[^*]+))\*\*)$/,
        type: this.editor.schema.marks.bold,
      }),
      markInputRule({
        find: /(?<!\*)(\*(?!\s+\*)((?:[^*\n]+))\*(?!\s+\*))$/,
        type: this.editor.schema.marks.italic,
      }),
      markInputRule({
        find: /(~~(?!\s+~~)((?:[^~]+))~~(?!\s+~~))$/,
        type: this.editor.schema.marks.strike,
      }),
      markInputRule({
        find: /(\+\+(?!\s+\+\+)((?:[^+]+))\+\+(?!\s+\+\+))$/,
        type: this.editor.schema.marks.underline,
      }),
    ]
  },
})

export function createChatInputExtensions(options: CreateChatInputExtensionsOptions) {
  const {
    mentionUsers,
    loginUser,
    placeholder,
    getMentionItems,
    onMentionQuery,
    onMentionStart,
    onMentionUpdate,
    onMentionExit,
  } = options

  return [
    StarterKit.configure({
      paragraph: {
        HTMLAttributes: { class: 'chat-paragraph' },
      },
      strike: false,
      link: false,
      dropcursor: false,
      trailingNode: false,
    }),
    InlineMarkInputRules,
    InlineFile,
    MessageQuote,
    LinkWithPasteRespect.configure({
      linkOnPaste: false,
      autolink: false,
      markdownLinks: false,
      openOnClick: false,
    }),
    Strike.extend({
      addKeyboardShortcuts() {
        return { 'Mod-Alt-s': () => this.editor.commands.toggleStrike() }
      },
    }),
    Placeholder.configure({
      placeholder: () => placeholder ?? '请输入消息',
    }),
    CharacterCount.configure({
      limit: MAX_TEXT_LENGTH,
    }),
    TableKit.configure({
      table: { resizable: false },
    }),
    InlineImage,
    Mention.configure({
      HTMLAttributes: { class: 'mention-node' },
      renderHTML({ options: renderOptions, node }) {
        const uid = node.attrs.id || ''
        if (uid === MENTION_ALL_ID) {
          return [
            'span',
            {
              ...renderOptions.HTMLAttributes,
              'data-type': 'mention',
              'data-mention-all': 'true',
            },
            `@${MENTION_ALL_TEXT}`,
          ]
        }
        const member = mentionUsers.value.find((user) => user.uid === uid)
        const label = node.attrs.label || member?.nickname || uid
        const isSelf = uid === loginUser.value?.uid
        return [
          'span',
          {
            ...renderOptions.HTMLAttributes,
            'data-type': 'mention',
            ...(isSelf ? { 'data-mention-self': 'true' } : {}),
          },
          `@${label}`,
        ]
      },
      suggestion: {
        char: '@',
        allowedPrefixes: null,
        items: ({ query }) => {
          onMentionQuery(query)
          return getMentionItems(query)
        },
        allow: ({ editor, range }) => {
          if (editor.isActive('codeBlock')) return false
          if (range.to > range.from + 200) {
            editor.commands.deleteRange(range)
            return false
          }
          return true
        },
        render: () => ({
          onStart: onMentionStart,
          onUpdate: onMentionUpdate,
          onExit: onMentionExit,
        }),
      },
    }).extend({
      renderMarkdown(node) {
        const uid = node.attrs?.id || ''
        if (uid === MENTION_ALL_ID) return `@${MENTION_ALL_TEXT}`
        const member = mentionUsers.value.find((user) => user.uid === uid)
        const label = node.attrs?.label || member?.nickname || uid
        return label ? `@${label}` : ''
      },
    }),
    Markdown.configure({ markedOptions: { breaks: true } }),
  ]
}
