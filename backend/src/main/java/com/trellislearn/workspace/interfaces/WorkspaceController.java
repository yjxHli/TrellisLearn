package com.trellislearn.workspace.interfaces;

import com.fasterxml.jackson.databind.JsonNode;
import com.trellislearn.workspace.application.WorkspaceDtos;
import com.trellislearn.workspace.application.WorkspaceService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

/**
 * 学习工作台接口（plan.md 4.2 /workspace/*，T029/AC-193～AC-199/AC-201）。
 */
@RestController
@RequestMapping("/api/v1/workspace")
public class WorkspaceController {

    private final WorkspaceService workspaceService;

    public WorkspaceController(WorkspaceService workspaceService) {
        this.workspaceService = workspaceService;
    }

    @GetMapping("/summary")
    public WorkspaceDtos.SummaryResponse summary(@RequestParam(required = false) LocalDate date) {
        return workspaceService.summary(date);
    }

    @GetMapping("/sections")
    public List<WorkspaceDtos.SectionPreference> sections() {
        return workspaceService.sections();
    }

    @PutMapping("/sections")
    public List<WorkspaceDtos.SectionPreference> updateSections(@Valid @RequestBody SectionUpdateRequest request) {
        List<WorkspaceService.SectionUpdate> updates = request.modules() == null ? List.of()
                : request.modules().stream().map(item -> new WorkspaceService.SectionUpdate(item.moduleCode(),
                item.visible(), item.displayOrder(), item.layoutConfig())).toList();
        return workspaceService.updateSections(updates, request.reason());
    }

    public record SectionModuleRequest(@NotBlank(message = "模块标识不能为空") String moduleCode, Boolean visible,
                                       Integer displayOrder, JsonNode layoutConfig) {
    }

    public record SectionUpdateRequest(List<SectionModuleRequest> modules, String reason) {
    }
}
