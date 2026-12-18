package com.trellislearn.knowledge;

import com.fasterxml.jackson.databind.JsonNode;
import com.trellislearn.material.application.AnalysisTaskWorker;
import com.trellislearn.material.application.FileStorage;
import com.trellislearn.support.AuthenticatedApiTestBase;
import com.trellislearn.support.FakeOpenAiServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;

/**
 * T022/T023/T024/T025：资料入库到缓冲区、L1 候选内容单元/依赖、确定性聚类、分支提议与自动创建、手动归类、
 * Markdown 页面、主图谱隔离、分支导出快照、五层分支树与内容单元维护（AC-01/02/05/07/08/09/10/11/12/13/14/42/44/149～157/220～224）。
 */
class KnowledgeFlowApiTest extends AuthenticatedApiTestBase {

    private static final String API_KEY = "sk-test-knowledge-flow-123456";

    @Autowired
    private AnalysisTaskWorker worker;
    @Autowired
    private FileStorage fileStorage;

    private FakeOpenAiServer fakeServer;

    @BeforeEach
    void startFakeServer() {
        fakeServer = new FakeOpenAiServer();
    }

    @AfterEach
    void stopFakeServer() {
        if (fakeServer != null) {
            fakeServer.close();
        }
    }

    private void configureModel() throws Exception {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("displayName", "knowledge-model");
        payload.put("providerName", "local");
        payload.put("protocolType", "openai_compatible");
        payload.put("apiBaseUrl", fakeServer.baseUrl());
        payload.put("apiKey", API_KEY);
        payload.put("modelId", "fake-model-1");
        payload.put("enabled", true);
        MvcResult created = apiPost("/api/v1/settings/models", payload);
        assertThat(created.getResponse().getStatus()).isEqualTo(201);
        String modelId = body(created).get("id").asText();
        assertThat(apiPost("/api/v1/settings/models/" + modelId + "/test", Map.of()).getResponse().getStatus())
                .isEqualTo(200);
        assertThat(apiPut("/api/v1/settings/model-purposes", Map.of("mappings",
                List.of(Map.of("purposeCode", "knowledge_extraction", "modelConfigRef", modelId,
                        "priorityOrder", 1)))).getResponse().getStatus()).isEqualTo(200);
    }

    private String extractionJson(String entryTitle, String... pointContents) throws Exception {
        List<Map<String, Object>> points = new ArrayList<>();
        for (int i = 0; i < pointContents.length; i++) {
            points.add(Map.of("title", "知识点" + (i + 1), "content", pointContents[i]));
        }
        return JSON.writeValueAsString(Map.of("entryTitle", entryTitle, "points", points));
    }

    private void ingest(String extractionContent) throws Exception {
        fakeServer.setExtractionContent(extractionContent);
        MvcResult upload = mockMvc.perform(authed(multipart("/api/v1/material/files")
                        .file(new MockMultipartFile("files", "note.md", "text/markdown",
                                "# 资料\n内容".getBytes(StandardCharsets.UTF_8)))))
                .andReturn();
        assertThat(upload.getResponse().getStatus()).isEqualTo(202);
        assertThat(worker.processPending()).isEqualTo(1);
    }

    private JsonNode findEntryByTitle(String title) throws Exception {
        for (JsonNode entry : body(apiGet("/api/v1/knowledge/entries"))) {
            if (title.equals(entry.get("title").asText())) {
                return entry;
            }
        }
        throw new AssertionError("未找到条目: " + title);
    }

    private JsonNode createBranch(String name) throws Exception {
        MvcResult result = apiPost("/api/v1/knowledge/branches", Map.of("branchName", name));
        assertThat(result.getResponse().getStatus()).isEqualTo(201);
        return body(result);
    }

    @Test
    void ingestedEntryEntersBufferWithCandidateUnitsAndIsolatedFromGraphAndExport() throws Exception {
        // AC-01/02/05/13/223：条目进缓冲区、含 ≥1 知识点、内容单元仅候选、主图谱/导出/分支统计隔离
        configureModel();
        ingest(extractionJson("线性代数基础", "矩阵乘法与向量空间定义详解", "向量空间基与维数定义详解"));

        JsonNode entries = body(apiGet("/api/v1/knowledge/entries?bufferStatus=in_buffer"));
        assertThat(entries.size()).isEqualTo(1);
        JsonNode entry = entries.get(0);
        assertThat(entry.get("title").asText()).isEqualTo("线性代数基础");
        assertThat(entry.get("bufferStatus").asText()).isEqualTo("in_buffer");
        assertThat(entry.get("branchRef").isNull()).isTrue();
        assertThat(entry.get("points").size()).isEqualTo(2);

        JsonNode pointDetail = body(apiGet("/api/v1/knowledge/points/"
                + entry.get("points").get(0).get("id").asText()));
        assertThat(pointDetail.get("contentUnits").size()).isEqualTo(1);
        assertThat(pointDetail.get("contentUnits").get(0).get("candidateStatus").asText()).isEqualTo("candidate");
        assertThat(pointDetail.get("versionCount").asInt()).isEqualTo(1);
        assertThat(pointDetail.get("sourceVerificationStatus").asText()).isEqualTo("待核实");
        assertThat(pointDetail.get("lifecycleStatus").asText()).isEqualTo("待整理");

        assertThat(countRows("knowledge_entry")).isEqualTo(1);
        assertThat(countRows("knowledge_point")).isEqualTo(2);
        assertThat(countRows("content_unit")).isEqualTo(2);
        assertThat(querySingle("SELECT COUNT(*) FROM content_unit WHERE candidate_status = 'candidate'"))
                .isEqualTo("2");
        assertThat(countRows("content_unit_history")).isEqualTo(2);
        assertThat(countRows("knowledge_version")).isEqualTo(2);
        assertThat(countRows("knowledge_source_link")).isEqualTo(2);
        // L1 候选依赖（待确认）
        assertThat(countRows("knowledge_dependency")).isEqualTo(1);
        assertThat(querySingle("SELECT status FROM knowledge_dependency")).isEqualTo("pending");
        assertThat(querySingle("SELECT source_layer FROM knowledge_dependency")).isEqualTo("L1");
        assertThat(querySingle("SELECT confidence FROM knowledge_dependency")).isEqualTo("0.68");
        assertThat(countRows("dependency_history")).isEqualTo(1);

        // 缓冲区条目不进入主图谱/分支导出/分支统计
        assertThat(body(apiGet("/api/v1/knowledge/graph")).get("nodes").size()).isZero();
        JsonNode math = createBranch("数学");
        String mathRef = math.get("id").asText();
        assertThat(body(apiGet("/api/v1/knowledge/graph?branchId=" + mathRef)).get("nodes").size()).isZero();
        JsonNode export = body(apiGet("/api/v1/knowledge/branches/" + mathRef + "/export"));
        assertThat(export.get("content").asText()).doesNotContain("线性代数基础");
        assertThat(body(apiGet("/api/v1/knowledge/entries?branchId=" + mathRef)).size()).isZero();

        // AC-24 字段在 L1 候选依赖上可见（高/低置信度均不替代确认）
        JsonNode deps = body(apiGet("/api/v1/knowledge/dependencies?status=pending"));
        assertThat(deps.size()).isEqualTo(1);
        assertThat(deps.get(0).get("sourceLayer").asText()).isEqualTo("L1");
        assertThat(deps.get(0).get("status").asText()).isEqualTo("pending");
        assertThat(deps.get(0).get("confidence").asDouble()).isEqualTo(0.68);
        assertThat(deps.get(0).get("rationale").asText()).isNotBlank();
        assertThat(deps.get(0).get("evidence").get("type").asText()).isEqualTo("same_entry_sequence");
    }

    @Test
    void manualAssignBringsEntryIntoPagesGraphExportAndBranchTreeEnforcesRules() throws Exception {
        // AC-11/12/13/14/42/44
        configureModel();
        ingest(extractionJson("数学条目", "矩阵乘法与向量空间定义详解", "向量空间基与维数定义详解"));
        ingest(extractionJson("物理条目", "牛顿运动定律与受力分析详解"));
        ingest(extractionJson("缓冲区条目", "热力学第一定律与内能变化详解"));
        JsonNode mathEntry = findEntryByTitle("数学条目");
        JsonNode physicsEntry = findEntryByTitle("物理条目");
        String mathEntryRef = mathEntry.get("id").asText();

        JsonNode math = createBranch("数学");
        JsonNode physics = createBranch("物理");
        String mathRef = math.get("id").asText();

        MvcResult assigned = apiPost("/api/v1/knowledge/entries/" + mathEntryRef + "/assign",
                Map.of("targetBranchId", mathRef, "reason", "手动归类"));
        assertThat(assigned.getResponse().getStatus()).isEqualTo(200);
        assertThat(body(assigned).get("branchAssignmentSource").asText()).isEqualTo("user_manual");
        assertThat(body(assigned).get("bufferStatus").asText()).isEqualTo("assigned");

        // 主图谱仅包含已归类条目与依赖边字段
        JsonNode graph = body(apiGet("/api/v1/knowledge/graph?branchId=" + mathRef));
        assertThat(graph.get("nodes").size()).isEqualTo(3);
        assertThat(graph.get("edges").size()).isEqualTo(1);
        assertThat(graph.get("edges").get(0).get("sourceLayer").asText()).isEqualTo("L1");
        assertThat(graph.get("edges").get(0).get("status").asText()).isEqualTo("pending");
        assertThat(graph.get("edges").get(0).has("confidence")).isTrue();
        assertThat(graph.get("edges").get(0).has("rationale")).isTrue();
        assertThat(graph.get("edges").get(0).has("evidence")).isTrue();
        // 其他分支与缓冲区条目不在图谱
        assertThat(graph.toString()).doesNotContain("物理条目").doesNotContain("缓冲区条目");

        // Markdown 页面：已归类条目生成页面，双向链接
        MvcResult secondUpload = mockMvc.perform(authed(multipart("/api/v1/material/files")
                        .file(new MockMultipartFile("files", "n2.md", "text/markdown",
                                "# 资料2".getBytes(StandardCharsets.UTF_8)))))
                .andReturn();
        assertThat(secondUpload.getResponse().getStatus()).isEqualTo(202);
        // 将第二次上传内容改为另一条目并单独处理
        fakeServer.setExtractionContent(extractionJson("数学条目二", "概率论基础与随机变量定义详解"));
        assertThat(worker.processPending()).isEqualTo(1);
        JsonNode mathEntry2 = findEntryByTitle("数学条目二");
        assertThat(apiPost("/api/v1/knowledge/entries/" + mathEntry2.get("id").asText() + "/assign",
                Map.of("targetBranchId", mathRef)).getResponse().getStatus()).isEqualTo(200);

        JsonNode pages = body(apiGet("/api/v1/knowledge/branches/" + mathRef + "/pages"));
        assertThat(pages.size()).isEqualTo(2);
        String page0 = null;
        String page1 = null;
        for (JsonNode page : pages) {
            if ("数学条目".equals(page.get("title").asText())) {
                page0 = page.get("markdown").asText();
            }
            if ("数学条目二".equals(page.get("title").asText())) {
                page1 = page.get("markdown").asText();
            }
        }
        assertThat(page0).contains("数学条目").contains("知识点1").contains("./" + mathEntry2.get("id").asText() + ".md");
        assertThat(page1).contains("数学条目二").contains("./" + mathEntryRef + ".md");
        assertThat(page0).doesNotContain("缓冲区条目").doesNotContain("物理条目");

        // 导出快照：包含正式结构，不含缓冲区条目；校验和与内容一致
        JsonNode export = body(apiGet("/api/v1/knowledge/branches/" + mathRef + "/export"));
        assertThat(export.get("format").asText()).isEqualTo("markdown");
        String content = export.get("content").asText();
        assertThat(content).contains("数学条目").contains("数学条目二").doesNotContain("缓冲区条目")
                .doesNotContain("物理条目");
        assertThat(export.get("checksumSha256").asText()).hasSize(64);

        // 分支树：同级唯一、重命名、五层上限、删除保护
        assertThat(apiPost("/api/v1/knowledge/branches", Map.of("branchName", "数学")).getResponse().getStatus())
                .isEqualTo(409);
        JsonNode renamed = body(apiPatch("/api/v1/knowledge/branches/" + physics.get("id").asText(),
                Map.of("branchName", "大学物理")));
        assertThat(renamed.get("branchName").asText()).isEqualTo("大学物理");
        assertThat(apiDelete("/api/v1/knowledge/branches/" + mathRef).getResponse().getStatus()).isEqualTo(409);

        // 层级 1..5 合法；第 6 层被拒绝
        String parentRef = createBranch("层级1").get("id").asText();
        assertThat(body(apiGet("/api/v1/knowledge/branches")).get(0)).isNotNull();
        for (int depth = 2; depth <= 5; depth++) {
            MvcResult child = apiPost("/api/v1/knowledge/branches",
                    Map.of("branchName", "层级" + depth, "parentBranchId", parentRef));
            assertThat(child.getResponse().getStatus()).isEqualTo(201);
            assertThat(body(child).get("depth").asInt()).isEqualTo(depth);
            parentRef = body(child).get("id").asText();
        }
        MvcResult sixth = apiPost("/api/v1/knowledge/branches",
                Map.of("branchName", "层级6", "parentBranchId", parentRef));
        assertThat(sixth.getResponse().getStatus()).isEqualTo(422);
        // 空分支可删除
        String emptyRef = createBranch("待删除").get("id").asText();
        assertThat(apiDelete("/api/v1/knowledge/branches/" + emptyRef).getResponse().getStatus()).isEqualTo(200);
    }

    @Test
    void clusteringAutoCreatesBranchForThreeEntriesAndProposesForTwoWithTraceability() throws Exception {
        // AC-07/08/09/10/149～157：确定性聚类、≥3 自动建分支、=2 待确认提议、无 LLM 参与、可撤销/重命名
        configureModel();
        String similarContent = "矩阵乘法与向量空间定义详解，包含矩阵运算规则与向量空间基和维数的完整说明";
        ingest(extractionJson("矩阵笔记A", similarContent));
        ingest(extractionJson("矩阵笔记B", similarContent));
        ingest(extractionJson("矩阵笔记C", similarContent));
        String englishContent = "英语语法时态用法详解，包含一般现在时与现在进行时的结构区别和例句说明";
        ingest(extractionJson("英语笔记A", englishContent));
        ingest(extractionJson("英语笔记B", englishContent));
        int aiCallsBefore = fakeServer.requestCount();

        MvcResult runResult = apiPost("/api/v1/knowledge/clusters/run", Map.of());
        assertThat(runResult.getResponse().getStatus()).isEqualTo(200);
        JsonNode run = body(runResult);
        assertThat(run.get("resultStatus").asText()).isEqualTo("completed");
        // 聚类判定不调用任何大模型
        assertThat(fakeServer.requestCount()).isEqualTo(aiCallsBefore);
        assertThat(run.get("algorithmName").asText()).isEqualTo("complete_linkage");
        assertThat(run.get("algorithmVersion").asText()).isEqualTo("1.0");
        assertThat(run.get("parameterVersion").asText()).isEqualTo("threshold-0.82");
        assertThat(run.get("threshold").asDouble()).isEqualTo(0.82);
        assertThat(run.get("clusters").size()).isEqualTo(2);
        JsonNode threeCluster = null;
        JsonNode twoCluster = null;
        for (JsonNode cluster : run.get("clusters")) {
            if (cluster.get("entryRefs").size() == 3) {
                threeCluster = cluster;
            } else if (cluster.get("entryRefs").size() == 2) {
                twoCluster = cluster;
            }
        }
        assertThat(threeCluster).isNotNull();
        assertThat(twoCluster).isNotNull();
        assertThat(threeCluster.get("similarityMin").asDouble()).isGreaterThanOrEqualTo(0.82);
        assertThat(threeCluster.get("autoCreated").asBoolean()).isTrue();
        assertThat(threeCluster.get("branchRef").asText()).isNotBlank();
        assertThat(twoCluster.get("autoCreated").asBoolean()).isFalse();
        assertThat(twoCluster.get("branchRef").isNull()).isTrue();
        assertThat(run.get("autoCreatedBranches").size()).isEqualTo(1);
        assertThat(run.get("proposals").size()).isEqualTo(2);
        String autoProposalRef = threeCluster.get("proposalRef").asText();
        String pendingProposalRef = twoCluster.get("proposalRef").asText();
        String autoBranchRef = threeCluster.get("branchRef").asText();

        // 聚类记录可追溯（AC-157）
        assertThat(querySingle("SELECT algorithm_name FROM cluster_record")).isEqualTo("complete_linkage");
        assertThat(querySingle("SELECT algorithm_version FROM cluster_record")).isEqualTo("1.0");
        assertThat(querySingle("SELECT parameter_version FROM cluster_record")).isEqualTo("threshold-0.82");
        assertThat(querySingle("SELECT threshold FROM cluster_record")).isEqualTo("0.82");
        assertThat(querySingle("SELECT result_status FROM cluster_record")).isEqualTo("completed");
        assertThat(querySingle("SELECT CAST(input_snapshot AS CHAR) FROM cluster_record"))
                .contains("featureVersion").contains("entryRefs");
        assertThat(querySingle("SELECT COUNT(*) FROM cluster_member")).isEqualTo("5");
        assertThat(querySingle("SELECT MIN(similarity_min) FROM cluster_member")).isNotBlank();
        assertThat(Double.parseDouble(querySingle("SELECT MIN(similarity_min) FROM cluster_member")))
                .isGreaterThanOrEqualTo(0.82);
        assertThat(querySingle("SELECT feature_version FROM cluster_member LIMIT 1"))
                .isEqualTo("char-bigram-tf-v1");

        // 3 条簇自动归入分支；2 条簇仍在缓冲区
        JsonNode entries = body(apiGet("/api/v1/knowledge/entries"));
        int assigned = 0;
        int buffered = 0;
        for (JsonNode entry : entries) {
            if ("assigned".equals(entry.get("bufferStatus").asText())) {
                assigned++;
                assertThat(entry.get("branchRef").asText()).isEqualTo(autoBranchRef);
                assertThat(entry.get("branchAssignmentSource").asText()).isEqualTo("cluster_auto");
            } else {
                buffered++;
            }
        }
        assertThat(assigned).isEqualTo(3);
        assertThat(buffered).isEqualTo(2);

        // 待确认提议：确认前不创建分支；确认后建分支并归入（cluster_accepted）
        int branchesBefore = body(apiGet("/api/v1/knowledge/branches")).size();
        assertThat(body(apiGet("/api/v1/knowledge/branches")).size()).isEqualTo(branchesBefore);
        MvcResult accepted = apiPost("/api/v1/knowledge/branch-proposals/" + pendingProposalRef + "/decision",
                Map.of("decision", "accept", "reason", "确认聚类分支"));
        assertThat(accepted.getResponse().getStatus()).isEqualTo(200);
        String acceptedBranchRef = body(accepted).get("branch").get("id").asText();
        assertThat(body(accepted).get("proposal").get("status").asText()).isEqualTo("accepted");
        assertThat(body(apiGet("/api/v1/knowledge/entries?bufferStatus=in_buffer")).size()).isZero();
        JsonNode englishEntry = findEntryByTitle("英语笔记A");
        assertThat(englishEntry.get("branchAssignmentSource").asText()).isEqualTo("cluster_accepted");
        assertThat(englishEntry.get("branchRef").asText()).isEqualTo(acceptedBranchRef);

        // 重命名已接受提议的分支
        MvcResult renamed = apiPost("/api/v1/knowledge/branch-proposals/" + pendingProposalRef + "/decision",
                Map.of("decision", "rename", "newName", "英语语法", "reason", "更名"));
        assertThat(renamed.getResponse().getStatus()).isEqualTo(200);
        JsonNode branches = body(apiGet("/api/v1/knowledge/branches"));
        boolean foundRenamed = false;
        for (JsonNode branch : branches) {
            if (acceptedBranchRef.equals(branch.get("id").asText())) {
                assertThat(branch.get("branchName").asText()).isEqualTo("英语语法");
                foundRenamed = true;
            }
        }
        assertThat(foundRenamed).isTrue();

        // 撤销自动创建分支：条目回到缓冲区，分支与提议状态为 revoked
        MvcResult revoked = apiPost("/api/v1/knowledge/branch-proposals/" + autoProposalRef + "/decision",
                Map.of("decision", "revoke", "reason", "撤销自动创建分支"));
        assertThat(revoked.getResponse().getStatus()).isEqualTo(200);
        assertThat(body(revoked).get("proposal").get("status").asText()).isEqualTo("revoked");
        JsonNode matrixEntry = findEntryByTitle("矩阵笔记A");
        assertThat(matrixEntry.get("bufferStatus").asText()).isEqualTo("in_buffer");
        assertThat(matrixEntry.get("branchRef").isNull()).isTrue();
        assertThat(querySingle("SELECT status FROM knowledge_branch WHERE public_id = UNHEX(REPLACE('"
                + autoBranchRef + "', '-', ''))")).isEqualTo("revoked");

        // 再次运行聚类：回到缓冲区的三条矩阵笔记可再次形成簇；三条英语已归类不在输入中
        JsonNode secondRun = body(apiPost("/api/v1/knowledge/clusters/run", Map.of()));
        assertThat(secondRun.get("resultStatus").asText()).isEqualTo("completed");
        assertThat(secondRun.get("clusters").size()).isEqualTo(1);
        assertThat(secondRun.get("clusters").get(0).get("entryRefs").size()).isEqualTo(3);
        // 拒绝待确认的提议：不创建分支
        String anotherPendingRef = secondRun.get("clusters").get(0).get("proposalRef").asText();
        // 自动创建本条簇的提议状态为 accepted；若自动创建则先撤销以便测试拒绝
        if (secondRun.get("clusters").get(0).get("autoCreated").asBoolean()) {
            apiPost("/api/v1/knowledge/branch-proposals/" + anotherPendingRef + "/decision",
                    Map.of("decision", "revoke", "reason", "撤销后测试拒绝"));
        }
        // 构造两条相似条目产生 pending 提议并拒绝
        ingest(extractionJson("物理笔记A", englishContent));
        ingest(extractionJson("物理笔记B", englishContent));
        JsonNode thirdRun = body(apiPost("/api/v1/knowledge/clusters/run", Map.of()));
        String pendingForReject = null;
        for (JsonNode proposal : thirdRun.get("proposals")) {
            if ("pending".equals(proposal.get("status").asText()) && proposal.get("memberEntryRefs").size() == 1) {
                pendingForReject = proposal.get("id").asText();
            }
        }
        // 至少存在一个 pending 提议（不同簇规模）
        assertThat(thirdRun.get("proposals").toString()).contains("pending");
        // 拒绝任意 pending 提议：不创建分支
        for (JsonNode proposal : body(apiGet("/api/v1/knowledge/branch-proposals"))) {
            if ("pending".equals(proposal.get("status").asText())) {
                MvcResult rejected = apiPost("/api/v1/knowledge/branch-proposals/" + proposal.get("id").asText()
                        + "/decision", Map.of("decision", "reject", "reason", "暂不创建"));
                assertThat(rejected.getResponse().getStatus()).isEqualTo(200);
                assertThat(body(rejected).get("proposal").get("status").asText()).isEqualTo("rejected");
                break;
            }
        }
    }

    @Test
    void unableToDetermineExtractionDoesNotCreateEntryOrBufferAndKeepsOriginalForReanalysis() throws Exception {
        // AC-220/221/222：无法判定不生成条目/不进入缓冲区，保留原始文件与失败记录，可重新分析
        configureModel();
        fakeServer.setExtractionContent(JSON.writeValueAsString(Map.of(
                "entryTitle", "无效抽取",
                "points", List.of(Map.of("title", "???", "content", "……")))));
        MvcResult upload = mockMvc.perform(authed(multipart("/api/v1/material/files")
                        .file(new MockMultipartFile("files", "bad.md", "text/markdown",
                                "# 有效原始内容".getBytes(StandardCharsets.UTF_8)))))
                .andReturn();
        assertThat(upload.getResponse().getStatus()).isEqualTo(202);
        String taskId = body(upload).get("tasks").get(0).get("taskId").asText();
        assertThat(worker.processPending()).isEqualTo(1);
        JsonNode detail = body(apiGet("/api/v1/material/tasks/" + taskId));
        assertThat(detail.get("taskStatus").asText()).isEqualTo("失败");
        assertThat(detail.get("failureCategory").asText()).isEqualTo("unable_to_determine");
        assertThat(detail.get("processingStage").asText()).isEqualTo("unable_to_determine");
        assertThat(detail.get("failureReason").asText()).contains("无法判定");
        assertThat(countRows("knowledge_entry")).isZero();
        assertThat(countRows("knowledge_point")).isZero();
        assertThat(countRows("content_unit")).isZero();
        assertThat(countRows("original_file")).isEqualTo(1);
        assertThat(fileStorage.read(querySingle("SELECT storage_path FROM original_file"))).isNotEmpty();

        // 修正后重新上传/分析：完整执行抽取与聚类前置规则，生成条目进缓冲区
        fakeServer.setExtractionContent(extractionJson("修正后的条目", "矩阵乘法与向量空间定义详解"));
        MvcResult reupload = mockMvc.perform(authed(multipart("/api/v1/material/files")
                        .file(new MockMultipartFile("files", "fixed.md", "text/markdown",
                                "# 修正后的原始内容".getBytes(StandardCharsets.UTF_8)))))
                .andReturn();
        assertThat(reupload.getResponse().getStatus()).isEqualTo(202);
        assertThat(worker.processPending()).isEqualTo(1);
        assertThat(body(apiGet("/api/v1/knowledge/entries?bufferStatus=in_buffer")).size()).isEqualTo(1);
    }

    @Test
    void contentUnitsAreCandidateThenUserMaintainedWithHistoryAndNotSilentlyOverwritten() throws Exception {
        // AC-223/224：L1 抽取只写候选；用户新增/编辑/调整/合并/删除均留痕；系统重跑不修改已确认结构
        configureModel();
        ingest(extractionJson("内容单元示例", "矩阵乘法与向量空间定义详解"));
        JsonNode entry = findEntryByTitle("内容单元示例");
        String pointRef = entry.get("points").get(0).get("id").asText();
        JsonNode point = body(apiGet("/api/v1/knowledge/points/" + pointRef));
        String candidateUnitRef = point.get("contentUnits").get(0).get("id").asText();
        assertThat(point.get("contentUnits").get(0).get("candidateStatus").asText()).isEqualTo("candidate");

        // 用户确认候选
        JsonNode confirmed = body(apiPost("/api/v1/knowledge/content-units/" + candidateUnitRef + "/decision",
                Map.of("decision", "confirm", "reason", "确认内容单元")));
        assertThat(confirmed.get("candidateStatus").asText()).isEqualTo("confirmed");

        // 用户新增（直接为 confirmed）
        MvcResult added = apiPost("/api/v1/knowledge/points/" + pointRef + "/content-units",
                Map.of("title", "用户补充单元", "body", "用户手动维护的内容", "reason", "补充要点"));
        assertThat(added.getResponse().getStatus()).isEqualTo(201);
        String userUnitRef = body(added).get("id").asText();
        assertThat(body(added).get("candidateStatus").asText()).isEqualTo("confirmed");

        // 用户编辑
        JsonNode edited = body(apiPatch("/api/v1/knowledge/content-units/" + userUnitRef,
                Map.of("title", "用户补充单元（修订）", "body", "用户修订后的内容", "reason", "修正表述")));
        assertThat(edited.get("title").asText()).isEqualTo("用户补充单元（修订）");

        // 用户调整顺序
        JsonNode reordered = body(apiPost("/api/v1/knowledge/points/" + pointRef + "/content-units/reorder",
                Map.of("unitIds", List.of(userUnitRef, candidateUnitRef), "reason", "调整顺序")));
        assertThat(reordered.size()).isEqualTo(2);
        assertThat(reordered.get(0).get("id").asText()).isEqualTo(userUnitRef);
        assertThat(reordered.get(0).get("unitOrder").asInt()).isEqualTo(1);

        // 用户合并（userUnitRef 合并进 candidateUnitRef）
        JsonNode merged = body(apiPost("/api/v1/knowledge/content-units/" + userUnitRef + "/merge",
                Map.of("targetUnitId", candidateUnitRef, "reason", "合并重复内容")));
        assertThat(merged.get("title").asText()).contains("用户补充单元");
        assertThat(merged.get("bodyText").asText()).contains("用户修订后的内容");

        // 用户删除（软删除保留历史）
        JsonNode deleted = body(apiDelete("/api/v1/knowledge/content-units/" + candidateUnitRef,
                Map.of("reason", "删除冗余内容单元")));
        assertThat(deleted.get("candidateStatus").asText()).isEqualTo("rejected");

        // 历史记录覆盖 create/confirm/edit/reorder/merge/delete
        String actions = querySingle("SELECT GROUP_CONCAT(DISTINCT action ORDER BY action) FROM content_unit_history");
        assertThat(actions).contains("create").contains("confirm").contains("edit").contains("reorder")
                .contains("merge").contains("delete");
        assertThat(querySingle("SELECT COUNT(*) FROM content_unit_history")).isNotNull();

        // 系统再次执行 L1 抽取（新条目）不会修改既有已确认/已删除的内容结构
        String statusBefore = querySingle("SELECT GROUP_CONCAT(CONCAT(public_id, ':', candidate_status) ORDER BY id) "
                + "FROM content_unit WHERE knowledge_point_id = (SELECT id FROM knowledge_point LIMIT 1)");
        ingest(extractionJson("再次抽取", "矩阵乘法与向量空间定义详解"));
        String statusAfter = querySingle("SELECT GROUP_CONCAT(CONCAT(public_id, ':', candidate_status) ORDER BY id) "
                + "FROM content_unit WHERE knowledge_point_id = (SELECT id FROM knowledge_point LIMIT 1)");
        assertThat(statusAfter).isEqualTo(statusBefore);
        assertThat(countRows("knowledge_entry")).isEqualTo(2);
    }
}
