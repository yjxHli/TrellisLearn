package com.trellislearn.material.interfaces;

import com.trellislearn.common.error.ApiException;
import com.trellislearn.common.error.ErrorCode;
import com.trellislearn.material.application.MaterialModels;
import com.trellislearn.material.application.MaterialService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * 资料中心接口（plan.md 4.2 /material/*，T019）。
 */
@RestController
@RequestMapping("/api/v1/material")
public class MaterialController {

    private final MaterialService materialService;

    public MaterialController(MaterialService materialService) {
        this.materialService = materialService;
    }

    @PostMapping(value = "/files", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<MaterialModels.UploadResult> upload(
            @RequestParam("files") List<MultipartFile> files,
            @RequestParam(value = "instruction", required = false) String instruction,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey) {
        List<MaterialService.IncomingFile> incoming = new ArrayList<>();
        for (MultipartFile file : files) {
            try {
                incoming.add(new MaterialService.IncomingFile(file.getOriginalFilename(), file.getContentType(),
                        file.getBytes()));
            } catch (IOException ex) {
                throw new ApiException(ErrorCode.VALIDATION_FAILED, "读取上传文件失败");
            }
        }
        MaterialModels.UploadResult result = materialService.upload(incoming, instruction, idempotencyKey);
        HttpStatus status = result.duplicate() ? HttpStatus.OK : HttpStatus.ACCEPTED;
        return ResponseEntity.status(status).body(result);
    }

    @GetMapping("/files")
    public List<MaterialModels.FileDetail> listFiles(@RequestParam(defaultValue = "0") int page,
                                                     @RequestParam(defaultValue = "20") int size) {
        return materialService.listFiles(page, size);
    }

    @GetMapping("/files/{fileId}")
    public MaterialModels.FileDetail getFile(@PathVariable String fileId) {
        return materialService.getFile(fileId);
    }

    @GetMapping("/tasks/{taskId}")
    public MaterialModels.TaskDetail getTask(@PathVariable String taskId) {
        return materialService.getTask(taskId);
    }

    @PostMapping("/tasks/{taskId}/retry")
    public MaterialModels.RetryResult retryTask(@PathVariable String taskId,
                                                @Valid @RequestBody RetryRequest request) {
        return materialService.retryTask(taskId, request.reason());
    }

    @PostMapping("/tasks/{taskId}/cancel")
    public MaterialModels.TaskDetail cancelTask(@PathVariable String taskId) {
        return materialService.cancelTask(taskId);
    }

    @PostMapping("/tasks/{taskId}/duplicate-decision")
    public MaterialModels.DuplicateDecisionResult decideDuplicateDecision(
            @PathVariable String taskId, @Valid @RequestBody DuplicateDecisionRequest request) {
        String effectiveTarget = request.targetEntryRef() != null && !request.targetEntryRef().isBlank()
                ? request.targetEntryRef() : request.targetEntryId();
        return materialService.decideDuplicateDecision(taskId, request.decision(), effectiveTarget, request.reason());
    }

    @PostMapping(value = "/reuploads", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.ACCEPTED)
    public MaterialModels.ReuploadResponse createReupload(
            @RequestParam("files") List<MultipartFile> files,
            @RequestParam(value = "instruction", required = false) String instruction,
            @RequestParam(value = "sourceFileId", required = false) String sourceFileId,
            @RequestParam(value = "targetEntryId", required = false) String targetEntryId,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey) {
        List<MaterialService.IncomingFile> incoming = new ArrayList<>();
        for (MultipartFile file : files) {
            try {
                incoming.add(new MaterialService.IncomingFile(file.getOriginalFilename(), file.getContentType(),
                        file.getBytes()));
            } catch (IOException ex) {
                throw new ApiException(ErrorCode.VALIDATION_FAILED, "读取上传文件失败");
            }
        }
        return materialService.createReupload(incoming, instruction, idempotencyKey, sourceFileId, targetEntryId);
    }

    @PostMapping("/reuploads/{reuploadId}/target")
    public MaterialModels.ReuploadResponse selectReuploadTarget(@PathVariable String reuploadId,
                                                                @Valid @RequestBody ReuploadTargetRequest request) {
        String target = request.targetEntryRef() != null && !request.targetEntryRef().isBlank()
                ? request.targetEntryRef() : request.targetEntryId();
        return materialService.selectReuploadTarget(reuploadId, target, request.reason());
    }

    public record RetryRequest(@NotBlank(message = "重试原因不能为空") String reason) {
    }

    public record DuplicateDecisionRequest(@NotBlank(message = "裁决不能为空") String decision,
                                           String targetEntryRef, String targetEntryId, String reason) {
    }

    public record ReuploadTargetRequest(String targetEntryRef, String targetEntryId, String reason) {
    }
}
