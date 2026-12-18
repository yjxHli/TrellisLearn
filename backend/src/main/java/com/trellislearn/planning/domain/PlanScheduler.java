package com.trellislearn.planning.domain;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;
import java.util.TreeMap;

/**
 * 基础计划日程生成（T031，spec 8.4/8.6）。
 * 确定性规则：仅已生效硬依赖约束顺序；待确认/非硬依赖/跨分支依赖不参与；拓扑序并列按知识点内部 id 升序；
 * 每日分配不超出用户可用时间；预计耗时超出单日预算时拆分任务而不压缩预计耗时。
 */
public final class PlanScheduler {

    private PlanScheduler() {
    }

    public record Point(long id, String publicId, String title, int estimatedMinutes, String estimateStatus) {
    }

    public record Dependency(long prerequisiteId, long dependentId) {
    }

    public record ScheduledTask(long pointId, String pointPublicId, String pointTitle, LocalDate taskDate,
                                int taskOrder, int allocatedMinutes, int pointEstimatedMinutes,
                                String primaryMode) {
    }

    public record Schedule(LocalDate startDate, LocalDate endDate, int totalDays, int dailyBudgetMinutes,
                           int effectiveDailyCapMinutes, List<ScheduledTask> tasks, List<String> orderedPointRefs) {
    }

    public static class InfeasibleException extends RuntimeException {
        public InfeasibleException(String message) {
            super(message);
        }
    }

    public static Schedule schedule(List<Point> points, List<Dependency> dependencies, int dailyBudgetMinutes,
                                    LocalDate startDate, Integer requestedTotalDays) {
        if (points == null || points.isEmpty()) {
            throw new InfeasibleException("该分支没有可安排的有效知识点");
        }
        if (dailyBudgetMinutes <= 0) {
            throw new InfeasibleException("每日可投入时长必须大于 0");
        }
        if (startDate == null) {
            throw new InfeasibleException("计划开始日期不能为空");
        }
        if (requestedTotalDays != null && requestedTotalDays < 1) {
            throw new InfeasibleException("总天数必须大于 0");
        }
        Map<Long, Point> pointById = new LinkedHashMap<>();
        for (Point point : points) {
            pointById.put(point.id(), point);
        }
        List<Dependency> effectiveDeps = new ArrayList<>();
        for (Dependency dep : dependencies) {
            if (pointById.containsKey(dep.prerequisiteId()) && pointById.containsKey(dep.dependentId())
                    && dep.prerequisiteId() != dep.dependentId()) {
                effectiveDeps.add(dep);
            }
        }
        List<Point> ordered = topologicalOrder(points, effectiveDeps);

        // 计算最小所需天数（按完整每日预算顺序填充）
        Allocation minimum = allocate(ordered, effectiveDeps, dailyBudgetMinutes, Integer.MAX_VALUE, startDate);
        int minDays = minimum.usedDays();
        int cap = dailyBudgetMinutes;
        int maxDays = Integer.MAX_VALUE;
        if (requestedTotalDays != null) {
            if (requestedTotalDays < minDays) {
                throw new InfeasibleException("每日可投入时长不足：至少需要 " + minDays + " 天，当前指定 "
                        + requestedTotalDays + " 天；不静默压缩预计耗时，请增加每日时长或放宽总天数");
            }
            int totalMinutes = ordered.stream().mapToInt(Point::estimatedMinutes).sum();
            cap = Math.min(dailyBudgetMinutes, Math.max(1, (int) Math.ceil((double) totalMinutes / requestedTotalDays)));
            maxDays = requestedTotalDays;
        }
        Allocation allocation = (requestedTotalDays == null)
                ? minimum
                : allocate(ordered, effectiveDeps, cap, maxDays, startDate);
        int usedDays = allocation.usedDays();
        LocalDate endDate = startDate.plusDays(usedDays - 1L);
        return new Schedule(startDate, endDate, usedDays, dailyBudgetMinutes, cap,
                allocation.tasks(), ordered.stream().map(Point::publicId).toList());
    }

    private static List<Point> topologicalOrder(List<Point> points, List<Dependency> dependencies) {
        Map<Long, Integer> indegree = new HashMap<>();
        Map<Long, List<Long>> outgoing = new HashMap<>();
        Set<Long> ids = new HashSet<>();
        for (Point point : points) {
            ids.add(point.id());
            indegree.put(point.id(), 0);
        }
        for (Dependency dep : dependencies) {
            outgoing.computeIfAbsent(dep.prerequisiteId(), key -> new ArrayList<>()).add(dep.dependentId());
            indegree.merge(dep.dependentId(), 1, Integer::sum);
        }
        PriorityQueue<Long> ready = new PriorityQueue<>(Comparator.naturalOrder());
        for (Map.Entry<Long, Integer> entry : indegree.entrySet()) {
            if (entry.getValue() == 0) {
                ready.add(entry.getKey());
            }
        }
        Map<Long, Point> pointById = new LinkedHashMap<>();
        for (Point point : points) {
            pointById.put(point.id(), point);
        }
        List<Point> ordered = new ArrayList<>();
        while (!ready.isEmpty()) {
            Long current = ready.poll();
            ordered.add(pointById.get(current));
            for (Long next : outgoing.getOrDefault(current, List.of())) {
                int remaining = indegree.merge(next, -1, Integer::sum);
                if (remaining == 0) {
                    ready.add(next);
                }
            }
        }
        if (ordered.size() != ids.size()) {
            throw new InfeasibleException("已生效硬依赖存在循环，无法生成学习计划");
        }
        return ordered;
    }

    private static Allocation allocate(List<Point> ordered, List<Dependency> dependencies, int cap, int maxDays,
                                       LocalDate startDate) {
        Map<Long, List<Long>> prerequisites = new HashMap<>();
        for (Dependency dep : dependencies) {
            prerequisites.computeIfAbsent(dep.dependentId(), key -> new ArrayList<>()).add(dep.prerequisiteId());
        }
        Map<Integer, Integer> dayUsed = new TreeMap<>();
        Map<Integer, Integer> dayOrder = new HashMap<>();
        Map<Long, Integer> pointLastDay = new HashMap<>();
        List<ScheduledTask> tasks = new ArrayList<>();
        int maxDayUsed = -1;
        for (Point point : ordered) {
            int day = 0;
            for (Long prerequisite : prerequisites.getOrDefault(point.id(), List.of())) {
                day = Math.max(day, pointLastDay.getOrDefault(prerequisite, 0));
            }
            int remaining = point.estimatedMinutes();
            while (remaining > 0) {
                if (day >= maxDays) {
                    throw new InfeasibleException("每日可投入时长不足：指定的总天数内无法完成全部任务，"
                            + "且不静默压缩预计耗时");
                }
                int used = dayUsed.getOrDefault(day, 0);
                int available = cap - used;
                if (available <= 0) {
                    day++;
                    continue;
                }
                int chunk = Math.min(remaining, available);
                int order = dayOrder.merge(day, 1, Integer::sum);
                tasks.add(new ScheduledTask(point.id(), point.publicId(), point.title(), startDate.plusDays(day),
                        order, chunk, point.estimatedMinutes(), "新知识学习"));
                dayUsed.put(day, used + chunk);
                pointLastDay.put(point.id(), Math.max(pointLastDay.getOrDefault(point.id(), 0), day));
                maxDayUsed = Math.max(maxDayUsed, day);
                remaining -= chunk;
                if (remaining > 0) {
                    day++;
                }
            }
        }
        int usedDays = maxDayUsed + 1;
        return new Allocation(usedDays, tasks);
    }

    private record Allocation(int usedDays, List<ScheduledTask> tasks) {
    }
}
