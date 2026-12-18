<script setup lang="ts">
defineProps<{ title: string; description: string }>();
</script>

<template>
  <main class="placeholder">
    <h1>{{ title }}</h1>
    <p>{{ description }}</p>
  </main>
</template>

<style scoped>
.placeholder {
  padding: 2rem;
}
</style>
