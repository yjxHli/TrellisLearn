package com.trellislearn.knowledge.application;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.trellislearn.common.error.ApiException;
import com.trellislearn.common.error.ConflictException;
import com.trellislearn.common.error.ErrorCode;
import com.trellislearn.common.error.ResourceNotFoundException;
import com.trellislearn.common.id.UuidBinary16Codec;
import com.trellislearn.common.id.UuidV7;
import com.trellislearn.common.time.DbTime;
import com.trellislearn.knowledge.domain.CompleteLinkageClusterer;
import com.trellislearn.knowledge.domain.TextFeatureExtractor;
import com.trellislearn.knowledge.infrastructure.KnowledgeDbRows;
import com.trellislearn.knowledge.infrastructure.KnowledgeMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 确定性聚类执行、聚类记录留痕、分支提议与自动创建/确认/撤销/重命名（T023 / AC-07/08/09/10/149～157）。
 */
@Service
public class ClusteringService {

    private static final String PROPOSAL_MARKER = " | proposal:";

    private final KnowledgeMapper mapper;
    private final KnowledgeService knowledgeService;
    private final Clock clock;
    private final ObjectMapper objectMapper;

    public ClusteringService(KnowledgeMapper mapper, KnowledgeService knowledgeService, Clock clock,
                             ObjectMapper objectMapper) {
        this.mapper = mapper;
        this.knowledgeService = knowledgeService;
        this.clock = clock;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public KnowledgeDtos.ClusterRunResult runClustering() {
        List<KnowledgeDbRows.EntryDb> bufferEntries = mapper.listEntries().stream()
                .filter(e -> "in_buffer".equals(e.bufferStatus()))
                .toList();
        List<CompleteLinkageClusterer.EntryInput> inputs = new ArrayList<>();
        Map<String, KnowledgeDbRows.EntryDb> entriesByRef = new LinkedHashMap<>();
        for (KnowledgeDbRows.EntryDb entry : bufferEntries) {
            String ref = UuidBinary16Codec.toCanonicalString(entry.publicId());
            StringBuilder text = new StringBuilder(entry.title()).append(' ');
            for (KnowledgeDbRows.PointDb point : mapper.listPointsByEntry(entry.id())) {
                text.append(point.title()).append(' ').append(knowledgeService.contentText(point.content())).append(' ');
            }
            inputs.add(new CompleteLinkageClusterer.EntryInput(ref, text.toString()));
            entriesByRef.put(ref, entry);
        }
        Instant started = clock.instant();
        CompleteLinkageClusterer.Result result = CompleteLinkageClusterer.cluster(inputs);
        Instant completed = clock.instant();
        LocalDateTime startedUtc = DbTime.toUtc(started);
        LocalDateTime completedUtc = DbTime.toUtc(completed);
        UUID recordPublicId = UuidV7.generate(started);

        List<Map<String, Object>> clusterSnapshots = new ArrayList<>();
        List<KnowledgeDtos.ClusterView> clusterViews = new ArrayList<>();
        List<KnowledgeDtos.BranchView> autoBranches = new ArrayList<>();
        List<KnowledgeDtos.BranchProposalView> proposals = new ArrayList<>();

        if ("completed".equals(result.resultStatus())) {
            for (CompleteLinkageClusterer.Cluster cluster : result.clusters()) {
                List<Long> memberIds = new ArrayList<>();
                for (String ref : cluster.entryRefs()) {
                    memberIds.add(entriesByRef.get(ref).id());
                }
                boolean autoCreate = memberIds.size() >= CompleteLinkageClusterer.MIN_AUTO_CREATE_SIZE;
                String proposedName = candidateName(cluster, entriesByRef);
                String rationale = "Complete-linkage 聚类簇（簇内任意两条目相似度均 ≥ 0.82，相似度下限 "
                        + cluster.similarityMin() + "），候选名称依据成员标题生成";
                UUID proposalPublicId = UuidV7.generate(completed);
                String proposalRef = proposalPublicId.toString();
                String branchRef = null;
                if (autoCreate) {
                    KnowledgeDbRows.BranchDb branch = createBranchForCluster(proposedName,
                            "聚类自动创建" + PROPOSAL_MARKER + proposalRef, completedUtc);
                    branchRef = UuidBinary16Codec.toCanonicalString(branch.publicId());
                    for (Long entryId : memberIds) {
                        mapper.assignEntry(entryId, branch.id(), "cluster_auto", completedUtc, completedUtc);
                    }
                    mapper.insertProposal(UuidBinary16Codec.encode(proposalPublicId), null, proposedName,
                            "聚类自动创建分支", rationale, "cluster_auto", "accepted", completedUtc, completedUtc);
                } else {
                    mapper.insertProposal(UuidBinary16Codec.encode(proposalPublicId), null, proposedName,
                            "待用户确认的聚类分支提议", rationale, "cluster", "pending", null, completedUtc);
                }
                Map<String, Object> snapshot = new LinkedHashMap<>();
                snapshot.put("clusterKey", cluster.clusterKey());
                snapshot.put("entryRefs", cluster.entryRefs());
                snapshot.put("similarityMin", cluster.similarityMin());
                snapshot.put("autoCreated", autoCreate);
                snapshot.put("branchRef", branchRef);
                snapshot.put("proposalRef", proposalRef);
                clusterSnapshots.add(snapshot);
                clusterViews.add(new KnowledgeDtos.ClusterView(cluster.clusterKey(), cluster.entryRefs(),
                        cluster.similarityMin(), autoCreate, branchRef, proposalRef));
                if (autoCreate) {
                    KnowledgeDbRows.BranchDb branch = mapper.findBranchByPublicId(
                            UuidBinary16Codec.encode(UUID.fromString(branchRef)));
                    autoBranches.add(toBranchView(branch));
                }
                KnowledgeDbRows.BranchProposalDb proposal = mapper.findProposalByPublicId(
                        UuidBinary16Codec.encode(proposalPublicId));
                proposals.add(toProposalView(proposal, cluster.entryRefs()));
            }
        }

        Map<String, Object> inputSnapshotMap = new LinkedHashMap<>();
        inputSnapshotMap.put("entryRefs", inputs.stream().map(CompleteLinkageClusterer.EntryInput::entryRef).toList());
        inputSnapshotMap.put("featureVersion", TextFeatureExtractor.FEATURE_VERSION);
        Map<String, Object> resultSnapshotMap = new LinkedHashMap<>();
        resultSnapshotMap.put("clusters", clusterSnapshots);
        if (!"completed".equals(result.resultStatus())) {
            resultSnapshotMap.put("unableReason", "存在无法提取有效特征的条目，判定为无法判定（不生成簇与分支提议）");
        }
        mapper.insertClusterRecord(UuidBinary16Codec.encode(recordPublicId),
                CompleteLinkageClusterer.ALGORITHM_NAME, CompleteLinkageClusterer.ALGORITHM_VERSION,
                CompleteLinkageClusterer.PARAMETER_VERSION, BigDecimal.valueOf(CompleteLinkageClusterer.THRESHOLD),
                result.resultStatus(), json(inputSnapshotMap), json(resultSnapshotMap), startedUtc, completedUtc);
        KnowledgeDbRows.ClusterRecordDb recordDb =
                mapper.findClusterRecordByPublicId(UuidBinary16Codec.encode(recordPublicId));
        // 聚类记录写入后再补 cluster_record_id 关联
        linkProposalsToRecord(recordDb.id(), clusterSnapshots);
        linkClusterMembers(recordDb.id(), clusterSnapshots, entriesByRef);
        return new KnowledgeDtos.ClusterRunResult(recordPublicId.toString(), result.resultStatus(),
                CompleteLinkageClusterer.ALGORITHM_NAME, CompleteLinkageClusterer.ALGORITHM_VERSION,
                CompleteLinkageClusterer.PARAMETER_VERSION, CompleteLinkageClusterer.THRESHOLD, clusterViews,
                autoBranches, proposals,
                "completed".equals(result.resultStatus()) ? null : "存在无法提取有效特征的条目，无法判定");
    }

    public List<KnowledgeDtos.ClusterRunResult> listClusterRuns() {
        List<KnowledgeDbRows.ClusterRecordDb> records = mapper.listClusterRecords();
        List<KnowledgeDtos.BranchProposalView> allProposals = listProposals();
        List<KnowledgeDtos.ClusterRunResult> results = new ArrayList<>();
        for (KnowledgeDbRows.ClusterRecordDb record : records) {
            String recordRef = UuidBinary16Codec.toCanonicalString(record.publicId());
            JsonNode snapshot = readJson(record.resultSnapshot());
            List<KnowledgeDtos.ClusterView> clusters = new ArrayList<>();
            if (snapshot != null && snapshot.has("clusters")) {
                for (JsonNode node : snapshot.get("clusters")) {
                    List<String> refs = new ArrayList<>();
                    node.get("entryRefs").forEach(r -> refs.add(r.asText()));
                    clusters.add(new KnowledgeDtos.ClusterView(node.path("clusterKey").asText(), refs,
                            node.path("similarityMin").asDouble(), node.path("autoCreated").asBoolean(),
                            node.hasNonNull("branchRef") ? node.get("branchRef").asText() : null,
                            node.hasNonNull("proposalRef") ? node.get("proposalRef").asText() : null));
                }
            }
            results.add(new KnowledgeDtos.ClusterRunResult(recordRef, record.resultStatus(), record.algorithmName(),
                    record.algorithmVersion(), record.parameterVersion(), record.threshold().doubleValue(),
                    clusters, List.of(), allProposals.stream()
                    .filter(p -> recordRef.equals(p.clusterRecordRef())).toList(), null));
        }
        return results;
    }

    public List<KnowledgeDtos.BranchProposalView> listProposals() {
        List<KnowledgeDtos.BranchProposalView> views = new ArrayList<>();
        for (KnowledgeDbRows.BranchProposalDb proposal : mapper.listProposals()) {
            views.add(toProposalView(proposal, memberRefs(proposal)));
        }
        return views;
    }

    @Transactional
    public Map<String, Object> decideProposal(String proposalRef, String decision, String newName, String reason) {
        KnowledgeDbRows.BranchProposalDb proposal = mapper.findProposalByPublicId(parseUuid(proposalRef));
        if (proposal == null) {
            throw new ResourceNotFoundException("分支提议不存在");
        }
        Instant now = clock.instant();
        LocalDateTime nowUtc = DbTime.toUtc(now);
        Map<String, Object> response = new LinkedHashMap<>();
        switch (decision == null ? "" : decision) {
            case "accept" -> {
                if (!"pending".equals(proposal.status())) {
                    throw new ConflictException("仅待确认的分支提议可以接受");
                }
                List<String> memberRefs = memberRefs(proposal);
                KnowledgeDbRows.BranchDb branch = createBranchForCluster(proposal.proposedName(),
                        "聚类提议已确认" + PROPOSAL_MARKER + proposalRef, nowUtc);
                for (String ref : memberRefs) {
                    KnowledgeDbRows.EntryDb entry = mapper.findEntryByPublicId(
                            UuidBinary16Codec.encode(UUID.fromString(ref)));
                    if (entry != null && entry.branchId() == null) {
                        mapper.assignEntry(entry.id(), branch.id(), "cluster_accepted", nowUtc, nowUtc);
                    }
                }
                mapper.updateProposal(proposal.id(), "accepted", nowUtc, proposal.proposedName());
                response.put("branch", toBranchView(branch));
            }
            case "reject" -> {
                if (!"pending".equals(proposal.status())) {
                    throw new ConflictException("仅待确认的分支提议可以拒绝");
                }
                mapper.updateProposal(proposal.id(), "rejected", nowUtc, proposal.proposedName());
            }
            case "revoke" -> {
                if (!"accepted".equals(proposal.status())) {
                    throw new ConflictException("仅已接受的分支提议可以撤销");
                }
                KnowledgeDbRows.BranchDb branch = findBranchByProposalMarker(proposalRef);
                if (branch != null) {
                    for (KnowledgeDbRows.EntryDb entry : mapper.listEntries()) {
                        if (entry.branchId() != null && entry.branchId().equals(branch.id())) {
                            mapper.resetEntryToBuffer(entry.id(), nowUtc);
                        }
                    }
                    mapper.updateBranch(branch.id(), branch.branchName(), branch.description(),
                            branch.siblingOrder(), "revoked", nowUtc);
                }
                mapper.updateProposal(proposal.id(), "revoked", nowUtc, proposal.proposedName());
            }
            case "rename" -> {
                if (newName == null || newName.isBlank()) {
                    throw new ApiException(ErrorCode.VALIDATION_FAILED, "重命名必须提供新名称");
                }
                String trimmed = newName.trim();
                if ("accepted".equals(proposal.status())) {
                    KnowledgeDbRows.BranchDb branch = findBranchByProposalMarker(proposalRef);
                    if (branch == null) {
                        throw new ConflictException("未找到该提议创建的分支");
                    }
                    mapper.updateBranch(branch.id(), trimmed, branch.description(), branch.siblingOrder(),
                            branch.status(), nowUtc);
                }
                mapper.updateProposal(proposal.id(), proposal.status(), proposal.decisionAt(), trimmed);
            }
            default -> throw new ApiException(ErrorCode.VALIDATION_FAILED,
                    "分支提议裁决必须为 accept/reject/revoke/rename");
        }
        KnowledgeDbRows.BranchProposalDb updated = mapper.findProposalById(proposal.id());
        response.put("proposal", toProposalView(updated, memberRefs(updated)));
        response.put("reason", reason);
        return response;
    }

    private KnowledgeDbRows.BranchDb createBranchForCluster(String baseName, String description,
                                                            LocalDateTime nowUtc) {
        String name = baseName.length() > 200 ? baseName.substring(0, 200) : baseName;
        int suffix = 1;
        while (mapper.findBranchByName(null, name) != null) {
            suffix++;
            name = baseName + "-" + suffix;
        }
        UUID publicId = UuidV7.generate(clock.instant());
        mapper.insertBranch(UuidBinary16Codec.encode(publicId), null, name, description, 1,
                mapper.maxSiblingOrder(null) + 1, "active", nowUtc);
        return mapper.findBranchByPublicId(UuidBinary16Codec.encode(publicId));
    }

    private KnowledgeDbRows.BranchDb findBranchByProposalMarker(String proposalRef) {
        String marker = PROPOSAL_MARKER + proposalRef;
        for (KnowledgeDbRows.BranchDb branch : mapper.listBranches()) {
            if (branch.status().equals("active") && branch.description() != null
                    && branch.description().contains(marker)) {
                return branch;
            }
        }
        return null;
    }

    private void linkProposalsToRecord(long recordId, List<Map<String, Object>> clusterSnapshots) {
        // branch_proposal 通过独立事务外的第二次更新无法直接改 cluster_record_id（只读插入后补写需要 UPDATE）；
        // 这里通过 mapper 更新语句保持可追溯
        for (Map<String, Object> snapshot : clusterSnapshots) {
            Object proposalRef = snapshot.get("proposalRef");
            if (proposalRef == null) {
                continue;
            }
            KnowledgeDbRows.BranchProposalDb proposal = mapper.findProposalByPublicId(
                    UuidBinary16Codec.encode(UUID.fromString(proposalRef.toString())));
            if (proposal != null && proposal.clusterRecordId() == null) {
                mapper.linkProposalToCluster(proposal.id(), recordId);
            }
        }
    }

    private void linkClusterMembers(long recordId, List<Map<String, Object>> clusterSnapshots,
                                    Map<String, KnowledgeDbRows.EntryDb> entriesByRef) {
        for (Map<String, Object> snapshot : clusterSnapshots) {
            String clusterKey = snapshot.get("clusterKey").toString();
            double similarityMin = ((Number) snapshot.get("similarityMin")).doubleValue();
            @SuppressWarnings("unchecked")
            List<String> entryRefs = (List<String>) snapshot.get("entryRefs");
            for (String ref : entryRefs) {
                KnowledgeDbRows.EntryDb entry = entriesByRef.get(ref);
                if (entry != null) {
                    mapper.insertClusterMember(recordId, clusterKey, entry.id(),
                            BigDecimal.valueOf(similarityMin), TextFeatureExtractor.FEATURE_VERSION);
                }
            }
        }
    }

    private List<String> memberRefs(KnowledgeDbRows.BranchProposalDb proposal) {
        if (proposal.clusterRecordId() == null) {
            return List.of();
        }
        List<String> refs = new ArrayList<>();
        for (KnowledgeDbRows.ClusterMemberDb member : mapper.listClusterMembers(proposal.clusterRecordId())) {
            KnowledgeDbRows.EntryDb entry = mapper.findEntryById(member.entryId());
            if (entry != null) {
                refs.add(UuidBinary16Codec.toCanonicalString(entry.publicId()));
            }
        }
        return refs.stream().distinct().toList();
    }

    private String candidateName(CompleteLinkageClusterer.Cluster cluster,
                                 Map<String, KnowledgeDbRows.EntryDb> entriesByRef) {
        String firstTitle = entriesByRef.get(cluster.entryRefs().get(0)).title();
        String base = firstTitle.length() > 16 ? firstTitle.substring(0, 16) : firstTitle;
        return base + " 相关分支";
    }

    private KnowledgeDtos.BranchView toBranchView(KnowledgeDbRows.BranchDb branch) {
        String parentRef = branch.parentBranchId() == null ? null
                : UuidBinary16Codec.toCanonicalString(mapper.findBranchById(branch.parentBranchId()).publicId());
        return new KnowledgeDtos.BranchView(UuidBinary16Codec.toCanonicalString(branch.publicId()), parentRef,
                branch.branchName(), branch.description(), branch.depth(), branch.siblingOrder(), branch.status(),
                DbTime.fromUtc(branch.createdAt()));
    }

    private KnowledgeDtos.BranchProposalView toProposalView(KnowledgeDbRows.BranchProposalDb proposal,
                                                             List<String> memberRefs) {
        return new KnowledgeDtos.BranchProposalView(UuidBinary16Codec.toCanonicalString(proposal.publicId()),
                proposal.clusterRecordId() == null ? null : recordRef(proposal.clusterRecordId()),
                proposal.proposedName(), proposal.proposedDescription(), proposal.rationale(),
                proposal.proposalSource(), proposal.status(), DbTime.fromUtc(proposal.decisionAt()),
                DbTime.fromUtc(proposal.createdAt()), memberRefs);
    }

    private String recordRef(long recordId) {
        return mapper.listClusterRecords().stream().filter(r -> r.id() == recordId)
                .map(r -> UuidBinary16Codec.toCanonicalString(r.publicId())).findFirst().orElse(null);
    }

    private byte[] parseUuid(String value) {
        try {
            return UuidBinary16Codec.encode(UUID.fromString(value));
        } catch (IllegalArgumentException ex) {
            throw new ResourceNotFoundException("资源不存在");
        }
    }

    private JsonNode readJson(String value) {
        try {
            return value == null ? null : objectMapper.readTree(value);
        } catch (Exception ex) {
            return null;
        }
    }

    private String json(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception ex) {
            throw new IllegalStateException("JSON 序列化失败", ex);
        }
    }
}
