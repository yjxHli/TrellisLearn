<script setup lang="ts">
import { ref } from 'vue';
import { useRouter } from 'vue-router';
import { useAuthStore } from '@/stores/auth';

const router = useRouter();
const auth = useAuthStore();

const username = ref('owner');
const password = ref('');
const totpCode = ref('');
const errorMessage = ref('');
const submitting = ref(false);

async function submit() {
  errorMessage.value = '';
  if (!username.value.trim() || !password.value) {
    errorMessage.value = '请输入用户名与密码';
    return;
  }
  submitting.value = true;
  try {
    await auth.login(username.value.trim(), password.value, totpCode.value.trim() || undefined);
    await router.push('/');
  } catch (error) {
    errorMessage.value = error instanceof Error ? error.message : '登录失败';
  } finally {
    submitting.value = false;
  }
}
</script>

<template>
  <main class="login-page">
    <h1>Owner 登录</h1>
    <form class="login-form" @submit.prevent="submit">
      <label>
        用户名
        <input v-model="username" name="username" autocomplete="username" required />
      </label>
      <label>
        密码
        <input v-model="password" name="password" type="password" autocomplete="current-password" required />
      </label>
      <label>
        TOTP 验证码（公网访问必填）
        <input v-model="totpCode" name="totpCode" autocomplete="one-time-code" />
      </label>
      <button type="submit" :disabled="submitting">{{ submitting ? '登录中…' : '登录' }}</button>
      <p v-if="errorMessage" class="error" role="alert">{{ errorMessage }}</p>
    </form>
  </main>
</template>

<style scoped>
.login-page {
  max-width: 420px;
  margin: 4rem auto;
  padding: 2rem;
  background: #fff;
  border-radius: 8px;
  box-shadow: 0 2px 12px rgba(0, 0, 0, 0.08);
}
.login-form {
  display: flex;
  flex-direction: column;
  gap: 1rem;
}
.login-form label {
  display: flex;
  flex-direction: column;
  gap: 0.35rem;
  font-size: 0.9rem;
}
.login-form input {
  padding: 0.5rem;
  border: 1px solid #cbd5e1;
  border-radius: 4px;
}
.error {
  color: #b91c1c;
}
</style>
