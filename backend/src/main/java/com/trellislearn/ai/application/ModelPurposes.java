package com.trellislearn.ai.application;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 模型用途与所需能力映射（spec 7.2.4 / REQ-100）。
 */
public final class ModelPurposes {

    public static final String CAP_TEXT = "text";
    public static final String CAP_VISION = "vision";
    public static final String CAP_STREAMING = "streaming";
    public static final String CAP_USAGE_RETURN = "usage_return";
    public static final List<String> ALL_CAPABILITIES = List.of(CAP_TEXT, CAP_VISION, CAP_STREAMING, CAP_USAGE_RETURN);

    public static final String STATUS_UNTESTED = "untested";
    public static final String STATUS_PASSED = "passed";
    public static final String STATUS_FAILED = "failed";
    public static final String STATUS_UNSUPPORTED = "unsupported";
    public static final String STATUS_UNVERIFIABLE = "unverifiable";

    public static final String PURPOSE_IMAGE_PARSE = "image_parse";
    public static final String PURPOSE_TEXT_ANALYSIS = "text_analysis";
    public static final String PURPOSE_KNOWLEDGE_EXTRACTION = "knowledge_extraction";
    public static final String PURPOSE_CLASSIFICATION = "classification";
    public static final String PURPOSE_TAG_SUGGESTION = "tag_suggestion";
    public static final String PURPOSE_BRANCH_NAMING = "branch_naming";
    public static final String PURPOSE_LEARNING_ANALYSIS = "learning_analysis";

    private static final Map<String, String> PURPOSE_REQUIRED_CAPABILITY = new LinkedHashMap<>();

    static {
        PURPOSE_REQUIRED_CAPABILITY.put(PURPOSE_IMAGE_PARSE, CAP_VISION);
        PURPOSE_REQUIRED_CAPABILITY.put(PURPOSE_TEXT_ANALYSIS, CAP_TEXT);
        PURPOSE_REQUIRED_CAPABILITY.put(PURPOSE_KNOWLEDGE_EXTRACTION, CAP_TEXT);
        PURPOSE_REQUIRED_CAPABILITY.put(PURPOSE_CLASSIFICATION, CAP_TEXT);
        PURPOSE_REQUIRED_CAPABILITY.put(PURPOSE_TAG_SUGGESTION, CAP_TEXT);
        PURPOSE_REQUIRED_CAPABILITY.put(PURPOSE_BRANCH_NAMING, CAP_TEXT);
        PURPOSE_REQUIRED_CAPABILITY.put(PURPOSE_LEARNING_ANALYSIS, CAP_TEXT);
    }

    private ModelPurposes() {
    }

    public static boolean isKnownPurpose(String purposeCode) {
        return purposeCode != null && PURPOSE_REQUIRED_CAPABILITY.containsKey(purposeCode);
    }

    public static String requiredCapability(String purposeCode) {
        return PURPOSE_REQUIRED_CAPABILITY.get(purposeCode);
    }

    public static Map<String, String> initialValidationStatus() {
        Map<String, String> statuses = new LinkedHashMap<>();
        for (String capability : ALL_CAPABILITIES) {
            statuses.put(capability, STATUS_UNTESTED);
        }
        return statuses;
    }

    public static Map<String, Boolean> declaredCapabilities() {
        Map<String, Boolean> capabilities = new LinkedHashMap<>();
        for (String capability : ALL_CAPABILITIES) {
            capabilities.put(capability, true);
        }
        return capabilities;
    }
}
