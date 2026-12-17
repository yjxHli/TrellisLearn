import { describe, expect, it } from 'vitest';
import { mount } from '@vue/test-utils';
import App from './App.vue';
import { router } from './router';

describe('前端应用骨架（T003）', () => {
  it('挂载根组件并渲染路由首页', async () => {
    await router.push('/');
    await router.isReady();
    const wrapper = mount(App, { global: { plugins: [router] } });
    expect(wrapper.text()).toContain('TrellisLearn');
  });
});
