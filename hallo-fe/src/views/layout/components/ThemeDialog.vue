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
        </div>

        <v-divider class="my-3" />

        <!-- 主题色 -->
        <div class="theme-picker-title">主题色</div>
        <div class="theme-picker-grid">
          <div
            v-for="color in themeColors"
            :key="color"
            class="theme-swatch"
            :class="{ 'theme-swatch--active': primaryColor === color }"
            :style="{ background: color }"
            @click="setPrimaryColor(color)"
          >
            <v-icon v-if="primaryColor === color" icon="mdi-check" size="14" color="white" />
          </div>
        </div>
      </v-card-text>
    </v-card>
  </v-dialog>
</template>

<script lang="ts" setup>
  import { useTheme } from '@/composables/useTheme'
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

  const { primaryColor, themeMode, THEME_COLORS: themeColors, setPrimaryColor, setThemeMode } =
    useTheme()
</script>

<style lang="less" scoped>
  .theme-dialog-card {
    border-radius: 12px;
  }

  // 明暗模式选择
  .mode-grid {
    display: grid;
    grid-template-columns: 1fr 1fr;
    gap: 12px;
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
</style>
