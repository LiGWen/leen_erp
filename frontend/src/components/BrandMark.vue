<script setup lang="ts">
defineProps<{ size?: number }>()
</script>

<template>
  <svg :width="size || 38" :height="size || 38" viewBox="0 0 64 64" fill="none" xmlns="http://www.w3.org/2000/svg" aria-label="Leen ERP">
    <defs>
      <linearGradient :id="`brandGrad${size || 38}`" x1="0" y1="0" x2="64" y2="64" gradientUnits="userSpaceOnUse">
        <stop stop-color="#6366F1" />
        <stop offset="0.55" stop-color="#4F46E5" />
        <stop offset="1" stop-color="#06B6D4" />
      </linearGradient>
    </defs>
    <rect width="64" height="64" rx="17" :fill="`url(#brandGrad${size || 38})`" />
    <rect x="0.75" y="0.75" width="62.5" height="62.5" rx="16.25" stroke="white" stroke-opacity="0.22" stroke-width="1.5" />
    <path d="M20 16.5V47.5H45" stroke="white" stroke-width="7" stroke-linecap="round" stroke-linejoin="round" />
    <circle cx="43.5" cy="21.5" r="5" fill="#A5F3FC" />
  </svg>
</template>
