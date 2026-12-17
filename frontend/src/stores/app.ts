import { defineStore } from 'pinia';

/** Pinia 仅管理客户端界面状态，不复制服务端业务规则。 */
export const useAppStore = defineStore('app', {
  state: () => ({
    bootstrapped: false
  }),
  actions: {
    markBootstrapped() {
      this.bootstrapped = true;
    }
  }
});
