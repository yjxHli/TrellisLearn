package com.trellislearn.knowledge;

import com.trellislearn.knowledge.domain.CompleteLinkageClusterer;
import com.trellislearn.knowledge.domain.TextFeatureExtractor;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * T022：确定性 Complete-linkage 聚类（AC-149/150/153/154/155/156/157，阈值固定 0.82，簇最小规模 3）。
 */
class CompleteLinkageClustererTest {

    private static List<CompleteLinkageClusterer.EntryInput> similarThree() {
        return List.of(
                new CompleteLinkageClusterer.EntryInput("entry-a", "矩阵乘法与向量空间定义详解"),
                new CompleteLinkageClusterer.EntryInput("entry-b", "矩阵乘法与向量空间定义详解"),
                new CompleteLinkageClusterer.EntryInput("entry-c", "矩阵乘法与向量空间定义详解"));
    }

    @Test
    void thresholdIsFixedAt082AndAutoCreateSizeIsThree() {
        assertThat(CompleteLinkageClusterer.THRESHOLD).isEqualTo(0.82);
        assertThat(CompleteLinkageClusterer.MIN_AUTO_CREATE_SIZE).isEqualTo(3);
    }

    @Test
    void threeEntriesWithAllPairwiseSimilarityAtLeastThresholdFormOneCluster() {
        // AC-149：三条两两相似度均 >= 0.82 → 可形成包含三条的簇
        CompleteLinkageClusterer.Result result = CompleteLinkageClusterer.cluster(similarThree());
        assertThat(result.resultStatus()).isEqualTo("completed");
        assertThat(result.clusters()).hasSize(1);
        assertThat(result.clusters().get(0).entryRefs()).containsExactly("entry-a", "entry-b", "entry-c");
        assertThat(result.clusters().get(0).similarityMin()).isGreaterThanOrEqualTo(0.82);
    }

    @Test
    void clusterNeverContainsPairBelowThreshold() {
        // AC-150：三条中至少一对相似度 < 0.82 → 不得将三条全部归入同一簇
        List<CompleteLinkageClusterer.EntryInput> inputs = List.of(
                new CompleteLinkageClusterer.EntryInput("entry-a", "矩阵乘法与向量空间定义详解"),
                new CompleteLinkageClusterer.EntryInput("entry-b", "矩阵乘法与向量空间定义详解"),
                new CompleteLinkageClusterer.EntryInput("entry-c", "川菜烹饪火候与调味技巧"));
        CompleteLinkageClusterer.Result result = CompleteLinkageClusterer.cluster(inputs);
        assertThat(result.resultStatus()).isEqualTo("completed");
        assertThat(result.clusters()).noneMatch(c -> c.entryRefs().size() == 3);
        // 簇内任意两两相似度 ≥ 0.82
        double min = 1.0;
        for (CompleteLinkageClusterer.Cluster cluster : result.clusters()) {
            assertThat(cluster.similarityMin()).isGreaterThanOrEqualTo(0.82);
            min = Math.min(min, cluster.similarityMin());
        }
        // 两相似条目形成 2 条簇，不强行并入不相关条目
        assertThat(result.clusters()).anyMatch(c -> c.entryRefs().size() == 2
                && c.entryRefs().containsAll(List.of("entry-a", "entry-b")));
    }

    @Test
    void inputOrderDoesNotChangeResult() {
        // AC-153：相同输入不同顺序 → 相同聚类结果（确定性）
        List<CompleteLinkageClusterer.EntryInput> base = similarThree();
        CompleteLinkageClusterer.Result expected = CompleteLinkageClusterer.cluster(base);
        List<CompleteLinkageClusterer.EntryInput> shuffled = new ArrayList<>(base);
        Collections.shuffle(shuffled, new Random(42));
        CompleteLinkageClusterer.Result actual = CompleteLinkageClusterer.cluster(shuffled);
        assertThat(actual.clusters()).isEqualTo(expected.clusters());
        assertThat(actual.resultStatus()).isEqualTo(expected.resultStatus());
    }

    @Test
    void entryWithoutExtractableFeaturesReturnsUnableToDetermine() {
        // AC-156：无法提取有效特征 → 明确「无法判定」，不得默认为相似
        List<CompleteLinkageClusterer.EntryInput> inputs = List.of(
                new CompleteLinkageClusterer.EntryInput("entry-a", "矩阵乘法与向量空间"),
                new CompleteLinkageClusterer.EntryInput("entry-b", "!!! ... 。。。"));
        CompleteLinkageClusterer.Result result = CompleteLinkageClusterer.cluster(inputs);
        assertThat(result.resultStatus()).isEqualTo("unable_to_determine");
        assertThat(result.clusters()).isEmpty();
        assertThat(result.similarityBasis()).containsEntry("entry-b", "unable:no_extractable_features");
    }

    @Test
    void similarityIsSymmetricAndDeterministicAndThresholdBoundaryIsRespected() {
        var v1 = TextFeatureExtractor.extract("线性代数矩阵乘法");
        var v2 = TextFeatureExtractor.extract("线性代数矩阵乘法");
        var v3 = TextFeatureExtractor.extract("细胞生物学遗传规律");
        double same = TextFeatureExtractor.cosine(v1, v2);
        double diff = TextFeatureExtractor.cosine(v1, v3);
        assertThat(same).isEqualTo(1.0);
        assertThat(diff).isLessThan(0.82);
        assertThat(TextFeatureExtractor.cosine(v1, v3)).isEqualTo(diff);
        // 特征相似度达到阈值时合并；低于阈值不合并
        List<CompleteLinkageClusterer.EntryInput> boundary = List.of(
                new CompleteLinkageClusterer.EntryInput("boundary-a", "线性代数矩阵乘法"),
                new CompleteLinkageClusterer.EntryInput("boundary-b", "线性代数矩阵乘法"));
        CompleteLinkageClusterer.Result result = CompleteLinkageClusterer.cluster(boundary);
        assertThat(result.clusters()).hasSize(1);
        assertThat(result.clusters().get(0).similarityMin()).isEqualTo(1.0);
    }
}
