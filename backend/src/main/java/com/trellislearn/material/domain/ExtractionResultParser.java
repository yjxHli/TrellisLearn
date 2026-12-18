package com.trellislearn.material.domain;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.List;

/**
 * 模型知识抽取结果解析与校验（SCN-01/REQ-02）：无效、空白或伪造结果必须显式失败。
 */
public final class ExtractionResultParser {

    public record ExtractedPoint(String title, String content) {
    }

    public record ExtractedEntry(String entryTitle, List<ExtractedPoint> points) {
    }

    private ExtractionResultParser() {
    }

    public static ExtractedEntry parse(String modelOutput, ObjectMapper objectMapper) {
        if (modelOutput == null || modelOutput.isBlank()) {
            throw new IllegalArgumentException("模型输出为空");
        }
        JsonNode root;
        try {
            root = objectMapper.readTree(stripCodeFence(modelOutput));
        } catch (Exception ex) {
            throw new IllegalArgumentException("模型输出不是合法 JSON");
        }
        String entryTitle = root.path("entryTitle").asText("").trim();
        JsonNode pointsNode = root.path("points");
        if (entryTitle.isEmpty() || !pointsNode.isArray() || pointsNode.isEmpty()) {
            throw new IllegalArgumentException("模型输出缺少条目标题或知识点");
        }
        List<ExtractedPoint> points = new ArrayList<>();
        for (JsonNode pointNode : pointsNode) {
            String title = pointNode.path("title").asText("").trim();
            String content = pointNode.path("content").asText("").trim();
            if (title.isEmpty() || content.isEmpty()) {
                throw new IllegalArgumentException("知识点缺少标题或内容");
            }
            points.add(new ExtractedPoint(title, content));
        }
        return new ExtractedEntry(entryTitle, points);
    }

    private static String stripCodeFence(String output) {
        String trimmed = output.trim();
        if (trimmed.startsWith("```")) {
            int firstNewline = trimmed.indexOf('\n');
            int lastFence = trimmed.lastIndexOf("```");
            if (firstNewline > 0 && lastFence > firstNewline) {
                return trimmed.substring(firstNewline + 1, lastFence).trim();
            }
        }
        return trimmed;
    }
}
