<!--
  Avatar — 只读头像展示：有头像显示头像，无头像显示首字符 + 按 text 生成的底色。
  不限实体类型（用户 / 空间 / 群皆可用）。其余 attrs（class 等）透传到根 v-avatar。

  用法:
    <Avatar :text="user.nickname" :avatar="user.avatar" size="38" />
    <Avatar :text="space.name" :avatar="space.avatar" rounded="lg">
      <div class="overlay">…</div>   叠加在头像上的内容，如相机遮罩
    </Avatar>

  Props:
    text     名称，无头像时取首字符，底色也由它派生
    avatar   头像值（默认头像文件名 / 上传路径 / 完整 URL），内部统一解析
    size     尺寸，默认 32
    rounded  圆角，透传给 v-avatar（如 "lg"）；缺省为圆形

  Slots:
    default  叠加在头像上的内容（如可编辑头像的相机遮罩）
-->
<template>
  <v-avatar :size="size" :color="color" :rounded="rounded">
    <v-img v-if="imgSrc" :src="imgSrc" cover />
    <span v-else>{{ initial }}</span>
    <slot />
  </v-avatar>
</template>

<script setup lang="ts">
  import { computed } from 'vue'
  import { resolveAvatarUrl } from '@/utils/avatarUtil'
  import toolService from '@/utils/toolUtil'

  interface Props {
    text?: string
    avatar?: string
    size?: number | string
    rounded?: boolean | string | number
  }

  const props = withDefaults(defineProps<Props>(), {
    text: '',
    avatar: '',
    size: 32,
    rounded: undefined,
  })

  const imgSrc = computed(() => resolveAvatarUrl(props.avatar))
  const color = computed(() => toolService.getAvatarColor(props.text || ''))
  const initial = computed(() => (props.text ? props.text.substring(0, 1) : '?'))
</script>
