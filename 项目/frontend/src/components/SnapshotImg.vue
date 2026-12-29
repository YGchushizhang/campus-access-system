<template>
  <div class="snapshot-box">
    <img v-if="src && !failed" :src="src" :alt="alt" @error="failed = true" />
    <img v-else :src="placeholder" :alt="alt" />
  </div>
</template>

<script setup>
import { ref, watch } from 'vue'

const props = defineProps({
  src: { type: String, default: '' },
  alt: { type: String, default: '抓拍图片' }
})

const failed = ref(false)
watch(
  () => props.src,
  () => {
    failed.value = false
  }
)

const placeholder =
  'data:image/svg+xml;utf8,' +
  encodeURIComponent(
    `<svg xmlns="http://www.w3.org/2000/svg" width="320" height="240" viewBox="0 0 320 240">
      <rect width="320" height="240" fill="#14263b"/>
      <circle cx="160" cy="92" r="38" fill="none" stroke="#5b7794" stroke-width="3"/>
      <path d="M94 208 C98 160 126 142 160 142 C194 142 222 160 226 208" fill="none" stroke="#5b7794" stroke-width="3"/>
      <text x="160" y="226" text-anchor="middle" fill="#7f9ab5" font-size="13" font-family="Microsoft YaHei">暂无抓拍图片</text>
      <line x1="60" y1="60" x2="260" y2="180" stroke="#3d5670" stroke-width="2"/>
      <line x1="260" y1="60" x2="60" y2="180" stroke="#3d5670" stroke-width="2"/>
    </svg>`
  )
</script>
