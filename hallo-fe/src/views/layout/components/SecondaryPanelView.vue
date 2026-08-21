<template>
  <div
    ref="panelRootRef"
    class="h-100 d-flex flex-column secondary-panel">
    <!-- 头部行：标题 + 「新回复」入口（仅存在未读 Tab 时显示，悬停出未读一览）+ 分隔线 + 关闭全部/收起面板 -->
    <div class="panel-header d-flex align-center flex-shrink-0">
      <div class="panel-header-title text-truncate">
        <v-icon
          v-if="panelStore.activeTabIcon"
          :icon="panelStore.activeTabIcon"
          size="17"
          class="mr-1" />
        {{ panelStore.activeTabTitle }}
      </div>
      <div
        v-if="panelStore.unreadTabs.length > 0"
        class="new-reply-wrap"
        @mouseenter="unreadHover = true"
        @mouseleave="unreadHover = false"
        @click="handleNewReplyClick"
      >
        <span class="new-reply-link">新回复</span>
        <transition name="unread-fade">
          <div
            v-if="unreadHover"
            class="unread-menu">
            <!-- 外层是透明 hover 过渡区（含顶部间隙，指针经过不触发 wrap 的 mouseleave） -->
            <div class="unread-menu-inner">
              <div
                v-for="tab in panelStore.unreadTabs"
                :key="tab.key"
                class="unread-menu-item"
                @click.stop="activateFromUnread(tab.key)"
              >
                <span class="unread-menu-title text-truncate">{{ tab.title }}</span>
                <span
                  v-if="tab.titleSuffix"
                  class="unread-menu-suffix flex-shrink-0"> - {{ tab.titleSuffix }}</span>
              </div>
            </div>
          </div>
        </transition>
      </div>
      <v-divider
        vertical
        class="mx-1 flex-shrink-0 ml-auto" />
      <v-btn
        icon="mdi-close-box-multiple-outline"
        size="small"
        variant="text"
        class="flex-shrink-0"
        title="关闭全部"
        @click="panelStore.closeAllTabs()"
      />
      <v-btn
        icon="mdi-chevron-double-right"
        size="small"
        variant="text"
        class="flex-shrink-0"
        title="收起面板"
        @click="panelStore.hidePanel()"
      />
    </div>
    <!-- Tab 行（Edge 风格：灰底条带，激活 Tab 白底与内容区无缝衔接） -->
    <div class="tab-bar d-flex flex-shrink-0">
      <div
        ref="tabListRef"
        class="tab-list d-flex align-center overflow-x-auto flex-grow-1 h-scrollbar"
        @wheel="onTabListWheel"
      >
        <div
          v-for="tab in panelStore.tabs"
          :key="tab.key"
          class="tab-item d-flex align-center"
          :class="{
            'tab-item-active': panelStore.isTabActive(tab.key),
            'tab-item-unread': tab.unreadDot,
          }"
          @click="panelStore.activate(tab.key)"
          @auxclick.middle="onTabMiddleClick($event, tab)"
          @mousedown.middle.prevent
        >
          <!-- 未读红点：绝对定位在 Tab 左上 padding 区内，不参与布局（宽度恒定且零额外空白） -->
          <span
            class="tab-dot"
            :class="{ 'tab-dot--on': tab.unreadDot }" />
          <span class="tab-title d-flex align-center min-w-0">
            <span class="tab-name text-truncate">{{ tab.title }}</span>
            <span
              v-if="tab.titleSuffix"
              class="tab-suffix flex-shrink-0"> - {{ tab.titleSuffix }}</span>
          </span>
          <v-icon
            icon="mdi-close"
            size="14"
            class="tab-close"
            @click.stop="handleTabClose(tab.key)"
          />
        </div>
      </div>
    </div>
    <!-- 激活 Tab 的内容组件（v-show 保持各 Tab 滚动/草稿状态） -->
    <div class="tab-content flex-1-1-0 overflow-hidden">
      <ThreadPanelView
        v-for="tab in panelStore.tabs"
        v-show="panelStore.isTabActive(tab.key)"
        :key="tab.key"
        :tab="tab"
      />
    </div>
  </div>
</template>

<script lang="ts" setup>
  import { useSecondaryPanelStore, type PanelTab } from '@/stores/secondaryPanelStore'
import ThreadPanelView from '@/views/chat/thread/ThreadPanelView.vue'
import { nextTick, onMounted, onUnmounted, ref, watch } from 'vue'

  const panelStore = useSecondaryPanelStore()

  // 「新回复」下拉菜单显隐（悬停控制，移出即隐藏）
  const unreadHover = ref(false)

  /** 直接点击链接 → 跳到最左侧未读消息列 */
  const handleNewReplyClick = () => {
    if (panelStore.unreadTabs.length > 0) {
      panelStore.jumpToNextUnread()
    }
  }

  /** 未读清空时入口卸载（v-if），同步重置 hover：避免再次挂载时菜单残留展开（mouseleave 不会触发） */
  watch(
    () => panelStore.unreadTabs.length,
    (len) => {
      if (len === 0) unreadHover.value = false
    }
  )

  /** 点击未读一览中的某项 → 跳到对应消息列并收起菜单 */
  const activateFromUnread = (key: string) => {
    panelStore.activate(key)
    // 菜单项 @click.stop 阻止了冒泡，document 级点击监听不会触发；菜单在面板内，视同面板内点击
    panelStore.setPanelFocused(true)
    unreadHover.value = false
  }

  // ========== 焦点跟踪（click 语义：面板内点击=有焦点；面板外点击/窗口失焦=无焦点） ==========
  const panelRootRef = ref<HTMLElement>()

  /**
   * document 级点击：面板内点击 → 聚焦并清除当前 Tab 红点；面板外点击 → 失焦。
   * v-menu/v-dialog 内容被 teleport 到 body（.v-overlay-container），既不属面板内也不属面板外，
   * 不据此改变焦点（避免点面板内消息的右键菜单项时误失焦）。
   */
  const onDocumentClick = (e: MouseEvent) => {
    const target = e.target as Node | null
    if (!target) return
    const rootEl = panelRootRef.value
    if (rootEl?.contains(target)) {
      panelStore.onPanelClick()
      return
    }
    if (target instanceof Element && target.closest('.v-overlay-container')) {
      return
    }
    panelStore.setPanelFocused(false)
  }

  /** 窗口失焦 / 标签页隐藏：一律视为离开（不看面板） */
  const onWindowBlur = () => {
    panelStore.setPanelFocused(false)
  }

  const onVisibilityChange = () => {
    if (document.visibilityState === 'hidden') {
      panelStore.setPanelFocused(false)
    }
  }

  onMounted(() => {
    document.addEventListener('click', onDocumentClick)
    window.addEventListener('blur', onWindowBlur)
    document.addEventListener('visibilitychange', onVisibilityChange)
  })

  onUnmounted(() => {
    document.removeEventListener('click', onDocumentClick)
    window.removeEventListener('blur', onWindowBlur)
    document.removeEventListener('visibilitychange', onVisibilityChange)
  })

  // Tab 列表（横向滚动容器）
  const tabListRef = ref<HTMLDivElement>()

  /** 滚轮 → 横向滚动：Tab 溢出时把纵向滚轮位移转为横向滚动（不溢出时不拦截，页面照常滚动） */
  const onTabListWheel = (e: WheelEvent) => {
    const el = tabListRef.value
    if (!el) return
    if (el.scrollWidth <= el.clientWidth + 1) return
    if (Math.abs(e.deltaY) > Math.abs(e.deltaX)) {
      e.preventDefault()
      el.scrollLeft += e.deltaY
    }
  }

  /** 鼠标中键点击 Tab → 关闭该 Tab（auxclick 不触发 document 级 click 监听，同 X 按钮显式置焦点） */
  const onTabMiddleClick = (e: MouseEvent, tab: PanelTab) => {
    e.preventDefault()
    panelStore.setPanelFocused(true)
    panelStore.closeTab(tab.key)
  }

  /** 关闭按钮（@click.stop 不触发 document 级焦点监听）：关闭本身即在面板内点击，置焦点 */
  const handleTabClose = (key: string) => {
    panelStore.setPanelFocused(true)
    panelStore.closeTab(key)
  }

  // 激活的 Tab 滚动到视野内：新打开的 Tab 追加在列表末尾，Tab 溢出时保证可见。
  // immediate：面板「关闭→打开」时组件 v-if 新挂载，active 值在 watch 建立前已变化
  // （如主面板右键「回复」首次打开副面板），需在挂载时也执行一次。
  // 同时监听 tabs 长度与标题：根消息异步加载后 setTabTitle 会使 Tab 变宽、列表变宽，
  // 靠右的激活 Tab 可能被推出可视区，标题/数量变化后需重新滚动
  const scrollActiveTabIntoView = () => {
    nextTick(() => {
      tabListRef.value
        ?.querySelector('.tab-item-active')
        ?.scrollIntoView({ inline: 'nearest', block: 'nearest' })
    })
  }

  watch(
    () => [
      panelStore.activeKey,
      panelStore.tabs.length,
      panelStore.tabs.map((t) => t.title).join('|'),
    ],
    scrollActiveTabIntoView,
    { immediate: true }
  )
</script>

<style lang="less" scoped>
  // 主题适配：背景/边框/文字全部用 surface/on-surface 变量，亮暗模式自动联动（useTheme 切换 .v-theme--dark）
  .secondary-panel {
    background: rgb(var(--v-theme-surface));
    border-left: 1px solid rgba(var(--v-theme-on-surface), 0.12);
    min-width: 0;
  }

  // ===== 头部行：标题 + 新回复 + 按钮（浅主题色工具栏层，与 Tab 行连成一体；规范同 .global-topbar） =====
  .panel-header {
    gap: 4px;
    padding: 0 4px 0 12px;
    height: 40px;
    background: rgba(var(--v-theme-primary), 0.12);
  }

  // 标题按内容宽度（不撑满），「新回复」紧贴其后；溢出收缩截断（min-width: 0）
  .panel-header-title {
    flex: 0 1 auto;
    min-width: 0;
    font-size: 15px;
    font-weight: 500;
    color: rgba(var(--v-theme-on-surface), 0.9);
    line-height: 40px;
  }

  // 「新回复」链接 + 下拉菜单
  .new-reply-wrap {
    position: relative;
    flex-shrink: 0;
    display: flex;
    align-items: center;
    align-self: stretch;
    cursor: pointer;
  }

  .new-reply-link {
    font-size: 13px;
    line-height: 1;
    padding: 4px 6px;
    border-radius: 4px;
    color: rgb(var(--v-theme-primary));
    text-decoration: underline;
    text-underline-offset: 3px;
    user-select: none;

    &:hover {
      background: rgba(var(--v-theme-primary), 0.1);
    }
  }


  .unread-menu {
    position: absolute;
    top: 100%;
    left: 0;
    z-index: 60;
    min-width: 200px;
    max-width: 280px;
    // 顶部透明过渡区（属于元素盒）：指针从链接移到卡片时不触发 wrap 的 mouseleave
    padding-top: 4px;
    pointer-events: auto;
  }

  .unread-menu-inner {
    padding: 4px 0;
    background: rgb(var(--v-theme-surface));
    border: 1px solid rgba(var(--v-theme-on-surface), 0.12);
    border-radius: 8px;
    box-shadow: 0 4px 16px rgba(0, 0, 0, 0.16);
  }

  .unread-menu-item {
    display: flex;
    align-items: center;
    gap: 4px;
    padding: 6px 12px;
    cursor: pointer;
    user-select: none;

    &:hover {
      background: rgba(var(--v-theme-on-surface), 0.06);
    }
  }

  .unread-menu-title {
    min-width: 0;
    font-size: 13px;
    color: rgba(var(--v-theme-on-surface), 0.85);
  }

  .unread-menu-suffix {
    font-size: 12px;
    color: rgba(var(--v-theme-on-surface), 0.5);
  }

  .unread-fade-enter-active,
  .unread-fade-leave-active {
    transition: opacity 0.15s ease;
  }

  .unread-fade-enter-from,
  .unread-fade-leave-to {
    opacity: 0;
  }

  // ===== Tab 行（主题色比头部深一档，形成层次；激活 Tab 白底向上顶出） =====
  // gap 5px：分隔线画在右侧 Tab 的 ::after，left -3px（线宽 1px 时中心恰为间隙中央，与两边各距 2.5px 且两端整数像素，渲染锐利）
  .tab-bar {
    background: rgba(var(--v-theme-primary), 0.16);
    border-bottom: 1px solid rgba(var(--v-theme-primary), 0.18);
    padding: 3px 4px 0 8px;
    gap: 5px;
    align-items: flex-end;
  }

  // 黑夜主题：工具栏深色底（主题色深色），分割线提高对比度保证可见（同 .global-topbar）
  .v-theme--dark .panel-header,
  .v-theme--dark .tab-bar {
    background: rgba(var(--v-theme-primary), 0.26);
  }

  // Tab 行暗色下再深一档（与亮色保持一致的层次差）
  .v-theme--dark .tab-bar {
    background: rgba(var(--v-theme-primary), 0.32);
    border-bottom: 1px solid rgba(var(--v-theme-primary), 0.34);
  }

  .tab-list {
    gap: 4px;

    // 横向滚动条与消息区（h-scrollbar）同粗细：h-scrollbar 只定义了纵向 width，横向需补 height
    &::-webkit-scrollbar {
      height: 6px;
    }
  }

  .tab-item {
    position: relative;
    isolation: isolate;
    flex: 0 0 auto;
    max-width: 200px;
    // 栈式标签页：顶部圆角、底部直角贴边，未激活透明底
    padding: 6px 8px 8px 12px;
    border-radius: 6px 6px 0 0;
    background: transparent;
    cursor: pointer;
    user-select: none;
    gap: 6px;

    &:hover {
      background: rgba(var(--v-theme-on-surface), 0.06);
    }
  }

  // Tab 间分隔线（画在右侧 Tab 上，位于间隙中央）：线落在 tab-bar 背景上，上下缩进避开圆角区。
  // 右侧 Tab 非激活 → 画在 ::after；右侧 Tab 激活 → 画在 ::before（::after 被顶部指示条占用，
  // 两规则互斥不会叠加；激活 Tab 无未读脉冲，::before 空闲）
  .tab-item + .tab-item:not(.tab-item-active)::after,
  .tab-item + .tab-item-active::before {
    content: '';
    position: absolute;
    left: -3px;
    top: 9px;
    bottom: 9px;
    width: 1px;
    background: rgba(var(--v-theme-on-surface), 0.12);
    pointer-events: none;
  }

  // 未读红点：绝对定位在 Tab 左上 padding 区内（12px 左 / 6px 上），不参与布局——
  // 宽度恒定、零额外空白；显隐用颜色切换（透明 ↔ error 色）
  .tab-dot {
    position: absolute;
    left: 4px;
    top: 50%;
    transform: translateY(-50%);
    width: 6px;
    height: 6px;
    border-radius: 50%;
    background: transparent;
    transition: background-color 0.15s ease;
    pointer-events: none;

    &--on {
      background: rgb(var(--v-theme-error));
    }
  }

  // 未读 Tab：整标签主题色微染呼吸脉冲（伪元素层位于内容之下，不与 hover/激活背景冲突）
  .tab-item-unread::before {
    content: '';
    position: absolute;
    inset: 0;
    z-index: -1;
    border-radius: inherit;
    background: rgba(var(--v-theme-primary), 0.06);
    animation: tab-unread-pulse 2.4s ease-in-out infinite;
    pointer-events: none;
  }

  @keyframes tab-unread-pulse {
    0%,
    100% {
      background: rgba(var(--v-theme-primary), 0.06);
    }
    50% {
      background: rgba(var(--v-theme-primary), 0.2);
    }
  }

  // 尊重系统「减少动态效果」：脉冲降级为静态红点
  @media (prefers-reduced-motion: reduce) {
    .tab-item-unread::before {
      animation: none;
    }
  }

  .tab-item-active {
    // 背景与内容区同色（surface）+ 同色底边阴影盖住条带底边框 → 无缝衔接（box-shadow 不产生布局/溢出）
    background: rgb(var(--v-theme-surface)) !important;
    box-shadow: 0 1px 0 rgb(var(--v-theme-surface));

    // 顶部主题色指示条：两端内缩进圆角内侧（不悬出弧线），小圆角收尾
    // （::after 为前景层，不与未读脉冲的 ::before 背景层冲突）
    &::after {
      content: '';
      position: absolute;
      top: 0;
      left: 5px;
      right: 5px;
      height: 3px;
      border-radius: 2px;
      background: rgb(var(--v-theme-primary));
      pointer-events: none;
    }

    .tab-title {
      font-weight: 500;
    }
  }

  .tab-title {
    font-size: 14px;
    // 未激活弱化（激活由 500 字重 + 白底 + 顶部色条三重强调）
    color: rgba(var(--v-theme-on-surface), 0.8);
    max-width: 100%;
    min-width: 0;
  }

  .tab-name {
    min-width: 0;
    max-width: 110px;
    overflow: hidden;
    text-overflow: ellipsis;
    white-space: nowrap;
  }

  .tab-suffix {
    color: rgba(var(--v-theme-on-surface), 0.6);
  }

  // 关闭按钮常显；hover 显示方形点击热区（灰底 + 红叉），负 margin 补偿 padding 保持布局不跳动
  .tab-close {
    color: rgba(var(--v-theme-on-surface), 0.45);
    flex-shrink: 0;
    padding: 3px;
    margin: -3px;
    border-radius: 4px;
    transition: background-color 0.15s ease;

    &:hover {
      color: #d32f2f;
      background: rgba(var(--v-theme-on-surface), 0.1);
    }
  }

  .tab-content {
    display: flex;
    flex-direction: column;
  }
</style>
