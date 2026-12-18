<script setup lang="ts">
import { computed, ref, watch } from 'vue';
import { RouterLink } from 'vue-router';
import type { CompletionView, SectionPreference, WorkspaceSummary } from '../api';

const props = defineProps<{ summary: WorkspaceSummary; savingSections?: boolean }>();
const emit = defineEmits<{
  (e: 'save-sections', modules: Array<{ moduleCode: string; visible: boolean; displayOrder: number }>): void;
}>();

const editableSections = ref<SectionPreference[]>([]);

watch(
  () => props.summary.sections,
  (sections) => {
    editableSections.value = [...sections]
      .sort((a, b) => a.displayOrder - b.displayOrder)
      .map((section) => ({ ...section }));
  },
  { immediate: true, deep: true }
);

const orderedVisibleSections = computed(() =>
  editableSections.value.filter((section) => section.visible).sort((a, b) => a.displayOrder - b.displayOrder)
);

function moveSection(index: number, direction: -1 | 1) {
  const target = index + direction;
  if (target < 0 || target >= editableSections.value.length) {
    return;
  }
  const copy = [...editableSections.value];
  const item = copy.splice(index, 1)[0];
  if (!item) {
    return;
  }
  copy.splice(target, 0, item);
  editableSections.value = copy.map((section, order) => ({ ...section, displayOrder: order + 1 }));
}

function toggleVisible(index: number) {
  const copy = [...editableSections.value];
  const current = copy[index];
  if (!current) {
    return;
  }
  copy[index] = { ...current, visible: !current.visible };
  editableSections.value = copy;
}

function saveSections() {
  emit(
    'save-sections',
    editableSections.value.map((section) => ({
      moduleCode: section.moduleCode,
      visible: section.visible,
      displayOrder: section.displayOrder
    }))
  );
}

function formatRate(percent: number | null | undefined): string {
  if (percent === null || percent === undefined) {
    return '暂无数据';
  }
  return `${percent.toFixed(2)}%`;
}

function progressOf(summary: WorkspaceSummary): CompletionView | null {
  return summary.progress;
}
</script>

<template>
  <section class="workspace-summary">
    <div v-if="summary.emptyState" class="guidance" data-testid="initialization-guidance">
      <h2>开始使用引导</h2>
      <ol>
        <li v-for="step in summary.initializationGuidance" :key="step.step">
          <RouterLink :to="step.route">{{ step.title }}</RouterLink>
          <span>：{{ step.description }}</span>
        </li>
      </ol>
    </div>

    <div class="quick-entries" data-testid="quick-entries">
      <RouterLink v-for="entry in summary.quickEntries" :key="entry.code" :to="entry.route" class="quick-link">
        {{ entry.label }}
      </RouterLink>
    </div>

    <div class="sections" data-testid="workspace-sections">
      <article v-for="section in orderedVisibleSections" :key="section.moduleCode" :data-section="section.moduleCode">
        <h2>{{ section.title }}</h2>

        <template v-if="section.moduleCode === 'today_tasks'">
          <ul data-testid="today-tasks">
            <li v-for="task in summary.todayTasks" :key="task.id">
              <span>{{ task.pointTitle }}</span>
              <span class="badge">{{ task.taskStatus }}</span>
              <span v-if="task.executionMarker" class="badge marker">{{ task.executionMarker }}</span>
              <span>{{ task.allocatedMinutes }} 分钟 · {{ task.primaryMode }}</span>
            </li>
          </ul>
          <p v-if="summary.todayTasks.length === 0">今日暂无学习任务</p>
        </template>

        <template v-else-if="section.moduleCode === 'reviews'">
          <ul data-testid="reviews">
            <li v-for="task in summary.reviews" :key="task.id">
              <span>{{ task.pointTitle }}</span>
              <span class="badge">{{ task.taskStatus }}</span>
            </li>
          </ul>
          <p v-if="summary.reviews.length === 0">暂无待复习知识</p>
        </template>

        <template v-else-if="section.moduleCode === 'pending'">
          <ul data-testid="pending-items">
            <li v-for="item in summary.pendingItems" :key="item.type">
              <RouterLink :to="item.route">{{ item.label }}</RouterLink>
              <span class="count">{{ item.count }}</span>
            </li>
          </ul>
          <p v-if="summary.pendingItems.length === 0">暂无待处理事项</p>
        </template>

        <template v-else-if="section.moduleCode === 'progress'">
          <div v-if="progressOf(summary)" data-testid="progress">
            <p>
              原始计划完成率：{{ formatRate(summary.progress?.rawCompletionRatePercent) }}
              （{{ summary.progress?.rawNumerator }} / {{ summary.progress?.rawDenominator }}）
            </p>
            <p>
              有效任务完成率：{{ summary.progress?.effectiveRateDisplay }}
              <template v-if="summary.progress && summary.progress.effectiveDenominator > 0">
                （{{ summary.progress?.effectiveNumerator }} / {{ summary.progress?.effectiveDenominator }}）
              </template>
            </p>
            <p class="hint">
              受限执行：{{ summary.progress?.restricted }} · 阶段性完成：{{ summary.progress?.partiallyCompleted }}
            </p>
          </div>
          <p v-else>暂无生效中的学习计划</p>
        </template>

        <template v-else-if="section.moduleCode === 'recent_records'">
          <ul data-testid="recent-records">
            <li v-for="record in summary.recentRecords" :key="record.id">
              <span>{{ record.pointTitle }}</span>
              <span>{{ record.fromStatus || '—' }} → {{ record.toStatus }}</span>
              <span class="hint">{{ record.reason }}</span>
            </li>
          </ul>
          <p v-if="summary.recentRecords.length === 0">暂无最近学习记录</p>
        </template>
      </article>
    </div>

    <section class="preferences" data-testid="section-preferences">
      <h2>模块顺序与显示</h2>
      <ul>
        <li v-for="(section, index) in editableSections" :key="section.moduleCode">
          <label>
            <input
              type="checkbox"
              :checked="section.visible"
              :data-visible-toggle="section.moduleCode"
              @change="toggleVisible(index)"
            />
            {{ section.title }}
          </label>
          <button type="button" :disabled="index === 0" @click="moveSection(index, -1)">上移</button>
          <button type="button" :disabled="index === editableSections.length - 1" @click="moveSection(index, 1)">
            下移
          </button>
        </li>
      </ul>
      <button type="button" :disabled="savingSections" @click="saveSections">
        {{ savingSections ? '保存中…' : '保存模块配置' }}
      </button>
    </section>
  </section>
</template>

<style scoped>
.workspace-summary {
  padding: 1.5rem;
  display: flex;
  flex-direction: column;
  gap: 1.25rem;
}
.guidance {
  background: #fff7ed;
  border: 1px solid #fdba74;
  border-radius: 6px;
  padding: 1rem;
}
.quick-entries {
  display: flex;
  gap: 0.75rem;
  flex-wrap: wrap;
}
.quick-link {
  padding: 0.35rem 0.75rem;
  background: #fff;
  border: 1px solid #cbd5e1;
  border-radius: 4px;
  text-decoration: none;
  color: #1e3a5f;
}
.sections {
  display: grid;
  gap: 1rem;
}
article {
  background: #fff;
  border-radius: 6px;
  padding: 1rem;
  box-shadow: 0 1px 4px rgba(15, 23, 42, 0.08);
}
article h2 {
  margin-top: 0;
  font-size: 1.05rem;
}
.badge {
  display: inline-block;
  padding: 0.1rem 0.45rem;
  border-radius: 999px;
  background: #e2e8f0;
  font-size: 0.8rem;
  margin: 0 0.35rem;
}
.marker {
  background: #fde68a;
}
.hint {
  color: #64748b;
  font-size: 0.85rem;
}
.preferences {
  background: #fff;
  padding: 1rem;
  border-radius: 6px;
}
.preferences ul {
  list-style: none;
  padding: 0;
  display: flex;
  flex-direction: column;
  gap: 0.4rem;
}
</style>
