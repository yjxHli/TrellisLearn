import { beforeEach, describe, expect, it } from 'vitest';
import { createPinia, setActivePinia } from 'pinia';
import { useAuthStore } from './auth';

describe('ISS-07 O-3 前端 Owner 判定', () => {
  beforeEach(() => {
    setActivePinia(createPinia());
  });

  it('任一已认证的唯一 Owner 用户名（含自定义用户名）均视为 Owner，不依赖固定 owner', () => {
    const store = useAuthStore();
    expect(store.isOwner).toBe(false);
    store.username = 'owner';
    expect(store.isOwner).toBe(true);
    store.username = 'custom-owner';
    expect(store.isOwner).toBe(true);
  });
});
