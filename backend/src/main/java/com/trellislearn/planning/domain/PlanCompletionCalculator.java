package com.trellislearn.planning.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 计划完成率统计（T030，spec 8.4.3 / AC-165～AC-171）。
 * 原始计划完成率 = 正式完成 / 原计划任务总数；有效任务完成率 = 正式完成 / (原计划任务总数 - 取消 - 跳过)。
 * 受限执行/阶段性完成是执行标记，不计入任何完成率分子；有效任务总数为 0 时显示「暂无有效任务」。
 */
public final class PlanCompletionCalculator {

    public static final String NO_EFFECTIVE_TASKS_DISPLAY = "暂无有效任务";

    private PlanCompletionCalculator() {
    }

    public record TaskState(long taskId, String taskDate, String taskStatus, String executionMarker) {
    }

    public record Result(int originalTotal, int rawNumerator, int rawDenominator, Double rawCompletionRatePercent,
                         int effectiveNumerator, int effectiveDenominator, Double effectiveCompletionRatePercent,
                         String effectiveRateDisplay, Map<String, Integer> statusCounts,
                         Map<String, Integer> markerCounts, int completedFormal, int cancelled, int skipped,
                         int delayed, int expiredIncomplete, int restricted, int partiallyCompleted) {
    }

    public static Result calculate(List<TaskState> states) {
        int originalTotal = states.size();
        int completedFormal = 0;
        int cancelled = 0;
        int skipped = 0;
        int delayed = 0;
        int expiredIncomplete = 0;
        int restricted = 0;
        int partiallyCompleted = 0;
        Map<String, Integer> statusCounts = new LinkedHashMap<>();
        Map<String, Integer> markerCounts = new LinkedHashMap<>();
        for (String status : List.of("待开始", "进行中", "已完成", "已延期", "已跳过", "已取消")) {
            statusCounts.put(status, 0);
        }
        for (String marker : List.of("受限执行", "阶段性完成")) {
            markerCounts.put(marker, 0);
        }
        for (TaskState state : states) {
            statusCounts.merge(state.taskStatus(), 1, Integer::sum);
            boolean markedPartialOrRestricted = "受限执行".equals(state.executionMarker())
                    || "阶段性完成".equals(state.executionMarker());
            if ("受限执行".equals(state.executionMarker())) {
                restricted++;
                markerCounts.merge("受限执行", 1, Integer::sum);
            }
            if ("阶段性完成".equals(state.executionMarker())) {
                partiallyCompleted++;
                markerCounts.merge("阶段性完成", 1, Integer::sum);
            }
            if ("已完成".equals(state.taskStatus()) && !markedPartialOrRestricted) {
                completedFormal++;
            }
            if ("已取消".equals(state.taskStatus())) {
                cancelled++;
            } else if ("已跳过".equals(state.taskStatus())) {
                skipped++;
            } else if ("已延期".equals(state.taskStatus())) {
                delayed++;
            }
            if (!"已完成".equals(state.taskStatus()) && !"已取消".equals(state.taskStatus())
                    && !"已跳过".equals(state.taskStatus()) && !markedPartialOrRestricted) {
                expiredIncomplete++;
            }
            // AC-166：带受限执行/阶段性完成标记的任务即使状态为已完成也不得计入分子；已由上方判断排除。
        }
        int effectiveDenominator = originalTotal - cancelled - skipped;
        Double rawRate = originalTotal == 0 ? null : percent(completedFormal, originalTotal);
        Double effectiveRate = effectiveDenominator <= 0 ? null : percent(completedFormal, effectiveDenominator);
        String effectiveDisplay = effectiveDenominator <= 0
                ? NO_EFFECTIVE_TASKS_DISPLAY
                : formatPercent(effectiveRate);
        return new Result(originalTotal, completedFormal, originalTotal, rawRate, completedFormal,
                Math.max(effectiveDenominator, 0), effectiveRate, effectiveDisplay, statusCounts, markerCounts,
                completedFormal, cancelled, skipped, delayed, expiredIncomplete, restricted, partiallyCompleted);
    }

    private static Double percent(int numerator, int denominator) {
        if (denominator == 0) {
            return null;
        }
        return BigDecimal.valueOf(numerator * 100L)
                .divide(BigDecimal.valueOf(denominator), 2, RoundingMode.HALF_UP)
                .doubleValue();
    }

    private static String formatPercent(Double value) {
        if (value == null) {
            return NO_EFFECTIVE_TASKS_DISPLAY;
        }
        return BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP).toPlainString() + "%";
    }
}
