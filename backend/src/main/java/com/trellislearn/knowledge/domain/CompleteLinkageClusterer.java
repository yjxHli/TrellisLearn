package com.trellislearn.knowledge.domain;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 确定性 Complete-linkage 聚类（spec 8.7.1 / 8.7.2，REQ-06 / AC-149～AC-157）。
 * 约束：簇内任意两条目相似度 ≥ 0.82；相同输入（与输入顺序无关）与参数产生相同结果；并列按规范排序确定性处理；
 * 无法判定时显式返回 unable_to_determine，不生成簇、不生成分支提议；不调用任何大模型。
 */
public final class CompleteLinkageClusterer {

    public static final String ALGORITHM_NAME = "complete_linkage";
    public static final String ALGORITHM_VERSION = "1.0";
    public static final String PARAMETER_VERSION = "threshold-0.82";
    public static final double THRESHOLD = 0.82;
    public static final int MIN_AUTO_CREATE_SIZE = 3;

    public record EntryInput(String entryRef, String text) {
    }

    public record Cluster(String clusterKey, List<String> entryRefs, double similarityMin) {
    }

    public record Result(String resultStatus, List<Cluster> clusters, Map<String, String> similarityBasis) {
        public boolean isUnableToDetermine() {
            return "unable_to_determine".equals(resultStatus);
        }
    }

    private CompleteLinkageClusterer() {
    }

    public static Result cluster(List<EntryInput> inputs) {
        List<EntryInput> canonical = new ArrayList<>(inputs == null ? List.of() : inputs);
        canonical.sort(Comparator.comparing(EntryInput::entryRef));
        Map<String, String> basis = new LinkedHashMap<>();
        Map<String, Map<String, Double>> features = new LinkedHashMap<>();
        for (EntryInput input : canonical) {
            if (input.entryRef() == null || input.entryRef().isBlank()) {
                return new Result("unable_to_determine", List.of(), basis);
            }
            Map<String, Double> vector = TextFeatureExtractor.extract(input.text());
            if (vector.isEmpty()) {
                basis.put(input.entryRef(), "unable:no_extractable_features");
                return new Result("unable_to_determine", List.of(), basis);
            }
            features.put(input.entryRef(), vector);
        }

        int n = canonical.size();
        List<List<String>> clusters = new ArrayList<>();
        for (EntryInput input : canonical) {
            List<String> singleton = new ArrayList<>();
            singleton.add(input.entryRef());
            clusters.add(singleton);
        }
        double[][] similarity = new double[n][n];
        for (int i = 0; i < n; i++) {
            similarity[i][i] = 1.0;
            for (int j = i + 1; j < n; j++) {
                Double sim = TextFeatureExtractor.cosine(features.get(canonical.get(i).entryRef()),
                        features.get(canonical.get(j).entryRef()));
                if (sim == null) {
                    return new Result("unable_to_determine", List.of(), basis);
                }
                similarity[i][j] = sim;
                similarity[j][i] = sim;
                basis.put(canonical.get(i).entryRef() + "|" + canonical.get(j).entryRef(), String.valueOf(sim));
            }
        }
        // 每个簇维护成员索引；簇键为最小 entryRef，保证并列时排序确定
        List<List<Integer>> clustersIdx = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            List<Integer> singleton = new ArrayList<>();
            singleton.add(i);
            clustersIdx.add(singleton);
        }
        while (true) {
            double bestSim = -1.0;
            int bestA = -1;
            int bestB = -1;
            for (int a = 0; a < clustersIdx.size(); a++) {
                for (int b = a + 1; b < clustersIdx.size(); b++) {
                    double linkSim = linkSimilarity(clustersIdx.get(a), clustersIdx.get(b), similarity);
                    if (linkSim > bestSim + 1e-12) {
                        bestSim = linkSim;
                        bestA = a;
                        bestB = b;
                    }
                }
            }
            if (bestA < 0 || bestSim < THRESHOLD - 1e-12) {
                break;
            }
            List<Integer> merged = new ArrayList<>(clustersIdx.get(bestA));
            merged.addAll(clustersIdx.get(bestB));
            merged.sort(Integer::compareTo);
            clustersIdx.remove(bestB);
            clustersIdx.set(bestA, merged);
        }
        List<Cluster> resultClusters = new ArrayList<>();
        for (List<Integer> members : clustersIdx) {
            if (members.size() < 2) {
                continue;
            }
            List<String> refs = new ArrayList<>();
            double minSim = 1.0;
            for (int i = 0; i < members.size(); i++) {
                refs.add(canonical.get(members.get(i)).entryRef());
                for (int j = i + 1; j < members.size(); j++) {
                    minSim = Math.min(minSim, similarity[members.get(i)][members.get(j)]);
                }
            }
            refs.sort(String::compareTo);
            resultClusters.add(new Cluster("cluster-" + refs.get(0), List.copyOf(refs),
                    Math.round(minSim * 10000.0) / 10000.0));
        }
        resultClusters.sort(Comparator.comparing(c -> c.entryRefs().get(0)));
        return new Result("completed", List.copyOf(resultClusters), basis);
    }

    private static double linkSimilarity(List<Integer> left, List<Integer> right, double[][] similarity) {
        double min = 1.0;
        for (int i : left) {
            for (int j : right) {
                min = Math.min(min, similarity[i][j]);
            }
        }
        return min;
    }
}
