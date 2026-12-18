package com.trellislearn.knowledge.domain;

import java.text.Normalizer;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * 统一、可追溯的文本特征提取（spec 8.7 / REQ-06 / REQ-156）。
 * 预处理：NFKC 归一化 + 小写 + 仅保留 Unicode 字母/数字；特征：字符二元组词频；相似度：余弦相似度（4 位小数）。
 * 无法提取有效特征时返回空向量（由聚类模块明确标记「无法判定」，不得默认为相似）。
 */
public final class TextFeatureExtractor {

    public static final String FEATURE_VERSION = "char-bigram-tf-v1";

    private TextFeatureExtractor() {
    }

    public static String normalize(String text) {
        if (text == null) {
            return "";
        }
        String normalized = Normalizer.normalize(text, Normalizer.Form.NFKC).toLowerCase(Locale.ROOT);
        StringBuilder builder = new StringBuilder();
        normalized.codePoints().forEach(cp -> {
            if (Character.isLetterOrDigit(cp)) {
                builder.appendCodePoint(cp);
            }
        });
        return builder.toString();
    }

    public static Map<String, Double> extract(String text) {
        String normalized = normalize(text);
        if (normalized.isEmpty()) {
            return Map.of();
        }
        Map<String, Double> features = new HashMap<>();
        int[] codePoints = normalized.codePoints().toArray();
        if (codePoints.length == 1) {
            features.merge(new String(codePoints, 0, 1), 1.0, Double::sum);
            return features;
        }
        for (int i = 0; i + 1 < codePoints.length; i++) {
            String bigram = new String(codePoints, i, 2);
            features.merge(bigram, 1.0, Double::sum);
        }
        return features;
    }

    public static boolean hasExtractableFeatures(String text) {
        return !extract(text).isEmpty();
    }

    /** 余弦相似度；任一向量为空返回 null（不可判定）。 */
    public static Double cosine(Map<String, Double> left, Map<String, Double> right) {
        if (left == null || right == null || left.isEmpty() || right.isEmpty()) {
            return null;
        }
        double dot = 0.0;
        for (Map.Entry<String, Double> entry : left.entrySet()) {
            Double other = right.get(entry.getKey());
            if (other != null) {
                dot += entry.getValue() * other;
            }
        }
        double normLeft = 0.0;
        for (double value : left.values()) {
            normLeft += value * value;
        }
        double normRight = 0.0;
        for (double value : right.values()) {
            normRight += value * value;
        }
        if (normLeft == 0.0 || normRight == 0.0) {
            return null;
        }
        double sim = dot / (Math.sqrt(normLeft) * Math.sqrt(normRight));
        return Math.round(sim * 10000.0) / 10000.0;
    }
}
