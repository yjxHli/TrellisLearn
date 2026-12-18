package com.trellislearn.material;

import com.fasterxml.jackson.databind.JsonNode;
import com.trellislearn.material.application.FileStorage;
import com.trellislearn.support.AuthenticatedApiTestBase;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * T018/T019：资料上传、格式/内容/大小校验、原文件持久化、异步任务状态与幂等提交（AC-73/74/75/105）。
 */
class MaterialUploadApiTest extends AuthenticatedApiTestBase {

    @Autowired
    private FileStorage fileStorage;

    static byte[] validPng(int width, int height) {
        byte[] png = new byte[40];
        byte[] signature = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A};
        System.arraycopy(signature, 0, png, 0, 8);
        png[11] = 13;
        png[12] = 'I';
        png[13] = 'H';
        png[14] = 'D';
        png[15] = 'R';
        png[16] = (byte) (width >>> 24);
        png[17] = (byte) (width >>> 16);
        png[18] = (byte) (width >>> 8);
        png[19] = (byte) width;
        png[20] = (byte) (height >>> 24);
        png[21] = (byte) (height >>> 16);
        png[22] = (byte) (height >>> 8);
        png[23] = (byte) height;
        return png;
    }

    private MvcResult uploadFiles(List<MockMultipartFile> files, String instruction, String idempotencyKey)
            throws Exception {
        var builder = multipart("/api/v1/material/files");
        for (MockMultipartFile file : files) {
            builder.file(file);
        }
        if (instruction != null) {
            builder.param("instruction", instruction);
        }
        if (idempotencyKey != null) {
            builder.header("Idempotency-Key", idempotencyKey);
        }
        return mockMvc.perform(authed(builder)).andReturn();
    }

    private MockMultipartFile md(String name, String content) {
        return new MockMultipartFile("files", name, "text/markdown", content.getBytes(StandardCharsets.UTF_8));
    }

    private MockMultipartFile png(String name, int width, int height) {
        return new MockMultipartFile("files", name, "image/png", validPng(width, height));
    }

    @Test
    void uploadRequiresOwnerSession() throws Exception {
        // AC-185：未认证不得访问资料中心
        MvcResult result = mockMvc.perform(multipart("/api/v1/material/files")
                        .file(md("a.md", "# 标题")))
                .andReturn();
        assertThat(result.getResponse().getStatus()).isEqualTo(401);
        assertThat(countRows("original_file")).isZero();
    }

    @Test
    void acceptsPngAndMarkdownPersistsOriginalFilesBeforeAsyncAnalysis() throws Exception {
        // AC-73 / AC-75 / REQ-01 / REQ-92：合法 PNG/MD 接收，原文件先落盘，再入队异步分析；指令可为空
        MvcResult result = mockMvc.perform(authed(multipart("/api/v1/material/files")
                        .file(png("笔记.png", 100, 100))
                        .file(md("markdown.md", "# 标题\n\n- 知识点 A\n- 知识点 B"))
                        .param("instruction", "   ")))
                .andReturn();
        assertThat(result.getResponse().getStatus()).isEqualTo(202);
        JsonNode response = body(result);
        assertThat(response.get("duplicate").asBoolean()).isFalse();
        assertThat(response.get("files").size()).isEqualTo(2);
        assertThat(response.get("tasks").size()).isEqualTo(2);
        assertThat(response.get("tasks").get(0).get("status").asText()).isEqualTo("待执行");
        assertThat(response.get("tasks").get(0).get("processingStage").asText()).isEqualTo("queued");

        assertThat(countRows("original_file")).isEqualTo(2);
        assertThat(countRows("analysis_task")).isEqualTo(2);
        assertThat(countRows("analysis_task_history")).isEqualTo(2);

        // 原文件已持久化到受控存储
        String storagePath = querySingle("SELECT storage_path FROM original_file ORDER BY id LIMIT 1");
        assertThat(storagePath).startsWith("originals/");
        assertThat(fileStorage.read(storagePath)).isNotEmpty();
        assertThat(querySingle("SELECT upload_status FROM original_file ORDER BY id LIMIT 1")).isEqualTo("stored");

        // 空指令采用默认处理；用户指令可为空
        assertThat(querySingle("SELECT user_instruction FROM analysis_task ORDER BY id LIMIT 1")).isNull();
        assertThat(querySingle("SELECT effective_instruction_snapshot FROM analysis_task ORDER BY id LIMIT 1"))
                .isNotBlank();

        // 任务状态可查询，尚未完成时明确显示排队状态
        String taskId = response.get("tasks").get(0).get("taskId").asText();
        JsonNode task = body(apiGet("/api/v1/material/tasks/" + taskId));
        assertThat(task.get("taskStatus").asText()).isEqualTo("待执行");
        assertThat(task.get("aiTask").isNull()).isTrue();
        assertThat(task.get("failureReason").isNull()).isTrue();

        // 自定义指令优先并原样保存
        MvcResult custom = uploadFiles(List.of(md("b.md", "# B\n内容")), "请提取数学公式", null);
        assertThat(custom.getResponse().getStatus()).isEqualTo(202);
        String customTaskId = body(custom).get("tasks").get(0).get("taskId").asText();
        JsonNode customTask = body(apiGet("/api/v1/material/tasks/" + customTaskId));
        assertThat(customTask.get("userInstruction").asText()).isEqualTo("请提取数学公式");
        assertThat(customTask.get("effectiveInstruction").asText()).isEqualTo("请提取数学公式");
    }

    @Test
    void rejectsUnsupportedFormatsMimeMismatchAndCorruptContent() throws Exception {
        // AC-73 / REQ-90 / SCN-01：非法格式、MIME/内容不一致、损坏与空内容全部在调用模型前拒绝
        assertThat(uploadFiles(List.of(new MockMultipartFile("files", "a.txt", "text/plain",
                "hello".getBytes(StandardCharsets.UTF_8))), null, null).getResponse().getStatus()).isEqualTo(415);

        assertThat(uploadFiles(List.of(new MockMultipartFile("files", "a.png", "text/markdown",
                "hello".getBytes(StandardCharsets.UTF_8))), null, null).getResponse().getStatus()).isEqualTo(415);

        assertThat(uploadFiles(List.of(new MockMultipartFile("files", "a.md", "text/markdown", validPng(10, 10))),
                null, null).getResponse().getStatus()).isEqualTo(415);

        assertThat(uploadFiles(List.of(new MockMultipartFile("files", "a.png", "image/png",
                "not-a-png".getBytes(StandardCharsets.UTF_8))), null, null).getResponse().getStatus()).isEqualTo(422);

        assertThat(uploadFiles(List.of(md("empty.md", "   \n  ")), null, null).getResponse().getStatus())
                .isEqualTo(422);

        // 批量含非法文件时整体拒绝，不产生部分落库
        MvcResult mixed = uploadFiles(List.of(md("ok.md", "# OK"), png("bad.png", 10_000, 10_000)), null, null);
        assertThat(mixed.getResponse().getStatus()).isEqualTo(413);
        assertThat(countRows("original_file")).isZero();
        assertThat(countRows("analysis_task")).isZero();

        // 错误响应说明原因且不泄露内部细节
        MvcResult unsupported = uploadFiles(List.of(new MockMultipartFile("files", "a.pdf", "application/pdf",
                "pdf".getBytes(StandardCharsets.UTF_8))), null, null);
        assertThat(body(unsupported).get("message").asText()).contains("PNG").contains("Markdown");
    }

    @Test
    void rejectsOversizedFilesAndExceededBatchCount() throws Exception {
        // AC-74 / REQ-91：超过服务端大小、像素、数量上限时拒绝且不发起模型调用
        byte[] bigMd = new byte[(2 * 1024 * 1024) + 10];
        java.util.Arrays.fill(bigMd, (byte) 'a');
        assertThat(uploadFiles(List.of(new MockMultipartFile("files", "big.md", "text/markdown", bigMd)),
                null, null).getResponse().getStatus()).isEqualTo(413);

        assertThat(uploadFiles(List.of(png("huge.png", 10_000, 10_000)), null, null).getResponse().getStatus())
                .isEqualTo(413);

        List<MockMultipartFile> six = List.of(md("1.md", "#1"), md("2.md", "#2"), md("3.md", "#3"),
                md("4.md", "#4"), md("5.md", "#5"), md("6.md", "#6"));
        assertThat(uploadFiles(six, null, null).getResponse().getStatus()).isEqualTo(422);

        assertThat(countRows("original_file")).isZero();
        assertThat(countRows("analysis_task")).isZero();
    }

    @Test
    void idempotencyKeyPreventsDuplicateTaskCreation() throws Exception {
        // AC-105：重复提交（相同幂等键）识别并返回既有任务，不重复创建
        MvcResult first = uploadFiles(List.of(md("dup.md", "# 重复内容")), null, "upload-key-1");
        assertThat(first.getResponse().getStatus()).isEqualTo(202);
        String firstTaskId = body(first).get("tasks").get(0).get("taskId").asText();

        MvcResult second = uploadFiles(List.of(md("dup.md", "# 重复内容")), null, "upload-key-1");
        assertThat(second.getResponse().getStatus()).isEqualTo(200);
        assertThat(body(second).get("duplicate").asBoolean()).isTrue();
        assertThat(body(second).get("tasks").get(0).get("taskId").asText()).isEqualTo(firstTaskId);
        assertThat(countRows("analysis_task")).isEqualTo(1);
        assertThat(countRows("original_file")).isEqualTo(1);
    }

    @Test
    void taskCanBeCancelledWhilePendingAndNonFailedTaskCannotBeRetried() throws Exception {
        MvcResult upload = uploadFiles(List.of(md("cancel.md", "# 待取消")), null, null);
        String taskId = body(upload).get("tasks").get(0).get("taskId").asText();

        // 非失败任务不可重试
        assertThat(apiPost("/api/v1/material/tasks/" + taskId + "/retry", Map.of("reason", "重试")).getResponse()
                .getStatus()).isEqualTo(409);
        // 缺少 reason 返回 422
        assertThat(apiPost("/api/v1/material/tasks/" + taskId + "/retry", Map.of()).getResponse().getStatus())
                .isEqualTo(422);

        MvcResult cancelled = apiPost("/api/v1/material/tasks/" + taskId + "/cancel", Map.of("confirmation", true));
        assertThat(cancelled.getResponse().getStatus()).isEqualTo(200);
        assertThat(body(cancelled).get("taskStatus").asText()).isEqualTo("已取消");
        assertThat(querySingle("SELECT task_status FROM analysis_task")).isEqualTo("已取消");
    }
}
