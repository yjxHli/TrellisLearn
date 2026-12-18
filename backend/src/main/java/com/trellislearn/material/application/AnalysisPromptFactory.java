package com.trellislearn.material.application;

import com.trellislearn.ai.application.ModelGateway;
import com.trellislearn.ai.application.ModelPurposes;
import com.trellislearn.material.infrastructure.MaterialDbRows;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;

/**
 * 资料分析提示构建：Markdown 走文本/知识抽取用途（不调用视觉模型），PNG 走图片解析（视觉）用途。
 */
@Component
public class AnalysisPromptFactory {

    public static final String SYSTEM_PROMPT = """
            你是学习资料知识抽取助手。请从给定内容与用户指令中抽取一个或多个知识点，并组成一个知识条目。
            严格输出 JSON，不要输出任何额外解释：
            {"entryTitle":"条目名称","points":[{"title":"知识点标题","content":"知识点内容"}]}
            """;

    public record AnalysisPrompt(String purposeCode, ModelGateway.Prompt prompt, String artifactFormat) {
    }

    private final MaterialProperties properties;

    public AnalysisPromptFactory(MaterialProperties properties) {
        this.properties = properties;
    }

    public AnalysisPrompt build(MaterialDbRows.AnalysisTaskDb task, MaterialDbRows.OriginalFileDb file,
                                byte[] content, int maxOutputTokens) {
        String instruction = task.effectiveInstructionSnapshot() == null
                ? properties.upload().defaultInstruction() : task.effectiveInstructionSnapshot();
        if ("image/png".equalsIgnoreCase(file.mimeType())) {
            String userText = "用户指令：" + instruction + "\n请识别图片中的学习内容并按约定 JSON 输出知识点。";
            ModelGateway.Prompt prompt = new ModelGateway.Prompt(SYSTEM_PROMPT, userText, content, "image/png",
                    maxOutputTokens);
            return new AnalysisPrompt(ModelPurposes.PURPOSE_IMAGE_PARSE, prompt, "extraction_json");
        }
        String markdown = new String(content, StandardCharsets.UTF_8);
        String userText = "用户指令：" + instruction + "\n\n资料内容：\n" + markdown;
        ModelGateway.Prompt prompt = new ModelGateway.Prompt(SYSTEM_PROMPT, userText, null, null, maxOutputTokens);
        return new AnalysisPrompt(ModelPurposes.PURPOSE_KNOWLEDGE_EXTRACTION, prompt, "extraction_json");
    }
}
