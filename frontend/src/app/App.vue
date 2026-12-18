<script setup lang="ts">
import { computed, onMounted } from 'vue';
import { RouterLink, RouterView, useRoute, useRouter } from 'vue-router';
import { APP_NAVIGATION } from './navigation';
import { useAuthStore } from '@/stores/auth';

const route = useRoute();
const router = useRouter();
const auth = useAuthStore();
const isLoginPage = computed(() => route.name === 'login');

onMounted(async () => {
  if (!auth.loaded) {
    await auth.loadCurrent();
  }
});

async function handleLogout() {
  await auth.logout();
  await router.push({ name: 'login' });
}
</script>

<template>
  <div class="app-shell">
    <header class="app-header">
      <RouterLink class="brand" to="/">TrellisLearn</RouterLink>
      <nav v-if="!isLoginPage" class="main-nav" aria-label="主导航">
        <RouterLink
          v-for="entry in APP_NAVIGATION"
          :key="entry.code"
          :to="entry.route"
          :data-nav-code="entry.code"
          :data-entry-type="entry.entryType"
          class="nav-link"
        >
          {{ entry.label }}
        </RouterLink>
      </nav>
      <div class="header-actions">
        <span v-if="auth.authenticated" class="current-user">{{ auth.username }}</span>
        <button v-if="auth.authenticated && !isLoginPage" type="button" class="btn-link" @click="handleLogout">
          退出登录
        </button>
      </div>
    </header>
    <RouterView />
  </div>
</template>

<style scoped>
.app-shell {
  min-height: 100vh;
  font-family: 'Segoe UI', 'Microsoft YaHei', sans-serif;
  color: #1f2933;
  background: #f5f7fa;
}
.app-header {
  display: flex;
  align-items: center;
  gap: 1.5rem;
  padding: 0.75rem 1.5rem;
  background: #1b2a41;
  color: #fff;
}
.brand {
  font-weight: 700;
  font-size: 1.15rem;
  color: #fff;
  text-decoration: none;
}
.main-nav {
  display: flex;
  flex-wrap: wrap;
  gap: 0.75rem;
  flex: 1;
}
.nav-link {
  color: #cbd5e1;
  text-decoration: none;
  padding: 0.25rem 0.5rem;
  border-radius: 4px;
}
.nav-link.router-link-active {
  color: #fff;
  background: #2f4b6e;
}
.header-actions {
  display: flex;
  align-items: center;
  gap: 0.75rem;
}
.btn-link {
  background: transparent;
  border: 1px solid #94a3b8;
  color: #e2e8f0;
  padding: 0.2rem 0.6rem;
  border-radius: 4px;
  cursor: pointer;
}
</style>
