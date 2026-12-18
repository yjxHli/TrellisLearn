import { defineStore } from 'pinia';
import * as authApi from '@/modules/auth/api';

export const useAuthStore = defineStore('auth', {
  state: () => ({
    username: '' as string,
    totpEnabled: false,
    loaded: false
  }),
  getters: {
    authenticated: (state) => state.username.length > 0,
    // 单一 Owner 账户模型（ISS-07 O-3）：已认证会话即当前唯一 Owner，不依赖固定用户名。
    isOwner: (state) => state.username.length > 0
  },
  actions: {
    async login(username: string, password: string, totpCode?: string) {
      const result = await authApi.login({ username, password, totpCode });
      this.username = result.username;
      this.totpEnabled = result.totpEnabled;
      this.loaded = true;
      return result;
    },
    async loadCurrent() {
      try {
        const me = await authApi.fetchMe();
        this.username = me.username;
        this.totpEnabled = me.totpEnabled;
      } catch {
        this.username = '';
      } finally {
        this.loaded = true;
      }
    },
    async logout() {
      try {
        await authApi.logout();
      } finally {
        this.username = '';
        this.loaded = true;
      }
    }
  }
});
