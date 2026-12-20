<script setup lang="ts">
import { computed } from 'vue'
import { statusInfo } from '@/utils/format'

const props = defineProps<{ status?: string; label?: string }>()
const info = computed(() => statusInfo(props.status, props.label))
</script>

<template>
  <span class="pill" :class="info.tone">{{ info.label }}</span>
</template>
