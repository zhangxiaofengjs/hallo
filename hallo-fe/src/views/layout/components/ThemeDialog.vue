<template>
  <v-dialog v-model="visible" max-width="360">
    <v-card class="theme-dialog-card">
      <v-card-title class="d-flex align-center pa-3 font-weight-bold">
        主题
        <v-spacer />
        <v-btn icon="mdi-close" variant="text" size="small" @click="visible = false" />
      </v-card-title>
      <v-divider />

      <v-card-text class="pa-3">
        <!-- 明暗模式 -->
        <div class="mode-grid">
          <div
            class="mode-card"
            :class="{ 'mode-card--active': themeMode === 'light' }"
            @click="setThemeMode('light')"
          >
            <v-icon icon="mdi-white-balance-sunny" size="28" class="mode-card-icon" />
            <span class="mode-card-label">白天</span>
            <v-icon
              v-if="themeMode === 'light'"
              icon="mdi-check-circle"
              size="18"
              class="mode-card-check"
            />
          </div>
          <div
            class="mode-card"
            :class="{ 'mode-card--active': themeMode === 'dark' }"
            @click="setThemeMode('dark')"
          >
            <v-icon icon="mdi-weather-night" size="28" class="mode-card-icon" />
            <span class="mode-card-label">黑天</span>
            <v-icon
              v-if="themeMode === 'dark'"
              icon="mdi-check-circle"
              size="18"
              class="mode-card-check"
            />
          </div>
          <!-- 鲜艳仅作用于浅色面板，黑天下面板恒近黑，置灰不可点避免“看似可选实则无效” -->
          <div
            class="mode-card"
            :class="{
              'mode-card--active': !themeMix && themeMode !== 'dark',
              'mode-card--disabled': themeMode === 'dark',
            }"
            :title="themeMode === 'dark' ? '黑天模式无需鲜艳' : undefined"
            @click="themeMode !== 'dark' && setThemeMix(!themeMix)"
          >
            <v-icon icon="mdi-palette-outline" size="28" class="mode-card-icon" />
            <span class="mode-card-label">鲜艳</span>
            <v-icon
              v-if="!themeMix && themeMode !== 'dark'"
              icon="mdi-check-circle"
              size="18"
              class="mode-card-check"
            />
          </div>
        </div>

        <v-divider class="my-3" />

        <!-- 主题色 -->
        <div class="theme-picker-title">主题色</div>
        <div class="theme-picker-grid">
          <v-tooltip
            v-for="color in themeColors"
            :key="color.value"
            location="top"
            :text="color.name"
            :content-props="tooltipContentProps(color.value)"
          >
            <template #activator="{ props }">
              <div
                v-bind="props"
                class="theme-swatch"
                :class="{ 'theme-swatch--active': primaryColor === color.value }"
                :style="{ background: color.value }"
                @click="setPrimaryColor(color.value)"
              >
                <!-- 勾选颜色按色块亮度取反色：浅色(如杏黄/自选浅色)上用黑勾，深色上用白勾 -->
                <v-icon
                  v-if="primaryColor === color.value"
                  icon="mdi-check"
                  size="14"
                  :color="getContrastText(color.value)"
                />
              </div>
            </template>
          </v-tooltip>

          <!-- 自选：原生取色器，点击弹出系统颜色面板 -->
          <v-tooltip location="top" text="自选">
            <template #activator="{ props }">
              <div
                v-bind="props"
                class="theme-swatch theme-swatch--custom"
                :class="{ 'theme-swatch--active': isCustomColor }"
                :style="isCustomColor ? { background: primaryColor } : undefined"
              >
                <v-icon
                  icon="mdi-plus"
                  size="20"
                  :color="isCustomColor ? getContrastText(primaryColor) : 'rgba(0, 0, 0, 0.45)'"
                />
                <input
                  type="color"
                  class="theme-color-input"
                  :value="primaryColor"
                  @input="onColorInput"
                />
              </div>
            </template>
          </v-tooltip>
        </div>
      </v-card-text>
    </v-card>
  </v-dialog>
</template>

<script lang="ts" setup>
  import { getContrastText, THEME_COLORS as themeColors, useThemeStore } from '@/stores/themeStore'
  import { storeToRefs } from 'pinia'
  import { computed } from 'vue'

  interface Props {
    modelValue: boolean
  }

  const props = defineProps<Props>()
  const emit = defineEmits<{
    'update:modelValue': [value: boolean]
  }>()

  const visible = computed({
    get: () => props.modelValue,
    set: (val: boolean) => emit('update:modelValue', val),
  })

  const themeStore = useThemeStore()
  // 状态用 storeToRefs 保持响应性（直接解构 store 会丢失响应）
  const { primaryColor, themeMode, themeMix } = storeToRefs(themeStore)
  const { setPrimaryColor, setThemeMode, setThemeMix } = themeStore

  // 当前主题色是否不在预设色板中（即用户自选色）
  const isCustomColor = computed(() => !themeColors.some((c) => c.value === primaryColor.value))

  const onColorInput = (event: Event) => {
    setPrimaryColor((event.target as HTMLInputElement).value)
  }

  // tooltip 内容元素样式：背景跟随色块颜色，文字色取反色保证对比度
  // （--tooltip-bg/--tooltip-text 供 common.less 的全局 v-tooltip 规则消费，未注入时回退为主题色底 + 白字）
  const tooltipContentProps = (hex: string) => ({
    style: {
      '--tooltip-bg': hex,
      '--tooltip-text': getContrastText(hex),
    },
  })
</script>

<style lang="less" scoped>
  .theme-dialog-card {
    border-radius: 12px;
  }

  // 明暗模式选择
  .mode-grid {
    display: grid;
    grid-template-columns: repeat(3, 1fr);
    gap: 8px;
  }

  .mode-card {
    position: relative;
    display: flex;
    flex-direction: column;
    align-items: center;
    gap: 6px;
    padding: 14px 8px;
    border-radius: 10px;
    border: 1px solid rgba(var(--v-theme-on-surface), 0.12);
    cursor: pointer;
    transition:
      border-color 0.2s,
      background-color 0.2s;

    &:hover {
      background: rgba(var(--v-theme-primary), 0.06);
    }

    &--active {
      border-color: rgb(var(--v-theme-primary));
      background: rgba(var(--v-theme-primary), 0.08);
    }

    // 黑天模式下「鲜艳」不可用：置灰、禁 hover 高亮
    &--disabled {
      opacity: 0.45;
      cursor: default;

      &:hover {
        background: transparent;
      }
    }
  }

  .mode-card-icon {
    color: rgba(var(--v-theme-on-surface), 0.7);
  }

  .mode-card--active .mode-card-icon {
    color: rgb(var(--v-theme-primary));
  }

  .mode-card-label {
    font-size: 14px;
    font-weight: 500;
    color: rgba(var(--v-theme-on-surface), 0.85);
  }

  .mode-card-check {
    position: absolute;
    top: 8px;
    right: 8px;
    color: rgb(var(--v-theme-primary));
  }

  // 主题色
  .theme-picker-title {
    font-size: 13px;
    font-weight: 600;
    color: rgba(var(--v-theme-on-surface), 0.6);
    margin-bottom: 2px;
  }

  .theme-picker-grid {
    display: grid;
    grid-template-columns: repeat(5, 1fr);
    gap: 8px;
  }

  .theme-swatch {
    width: 100%;
    aspect-ratio: 1;
    max-width: 44px;
    justify-self: center;
    border-radius: 50%;
    cursor: pointer;
    display: flex;
    align-items: center;
    justify-content: center;
    border: 2px solid transparent;
    transition:
      transform 0.15s,
      border-color 0.15s;

    &:hover {
      transform: scale(1.12);
    }

    &--active {
      border-color: rgba(var(--v-theme-on-surface), 0.35);
    }
  }

  // 自选色块：虚线圈提示可自定义，内部放原生颜色 input 覆盖整块，点击弹系统取色器
  .theme-swatch--custom {
    position: relative;
    border-style: dashed;
    border-color: rgba(var(--v-theme-on-surface), 0.35);
  }

  .theme-color-input {
    position: absolute;
    inset: 0;
    width: 100%;
    height: 100%;
    padding: 0;
    border: none;
    opacity: 0;
    cursor: pointer;
  }
</style>
