package com.allergyllm.platform.rag;

import com.allergyllm.platform.common.ApiResponse;
import com.allergyllm.platform.common.BizException;
import com.allergyllm.platform.common.ErrorCode;
import com.allergyllm.platform.common.PageView;
import com.allergyllm.platform.rag.document.RagDocumentService;
import com.allergyllm.platform.rag.document.RagSeedService;
import com.allergyllm.platform.rag.dto.RagReviewRequest;
import com.allergyllm.platform.rag.dto.RagViews;
import com.allergyllm.platform.security.SecurityUtils;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;

@RestController
@RequestMapping("/api/admin/rag")
public class RagAdminController {

    private final RagDocumentService documentService;
    private final RagSeedService seedService;

    public RagAdminController(RagDocumentService documentService, RagSeedService seedService) {
        this.documentService = documentService;
        this.seedService = seedService;
    }

    @Operation(summary = "上传药物知识文档（解析、清洗、分段、元数据、向量化，默认 PENDING）")
    @PostMapping(value = "/documents", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ApiResponse<RagViews.DocumentDetail> upload(
            @RequestParam(required = false) MultipartFile file,
            @RequestParam(required = false) String documentTitle,
            @RequestParam Long sourceId,
            @RequestParam(required = false) String docType,
            @RequestParam(required = false) Long applicableDrugId,
            @RequestParam(required = false) String applicableDrugNames,
            @RequestParam(required = false) String publishDate,
            @RequestParam(required = false) String revisionDate,
            @RequestParam(required = false) String version,
            @RequestParam(required = false) String rawText) {
        return ApiResponse.ok(documentService.upload(SecurityUtils.currentUser().userId(), file,
                documentTitle, sourceId, docType, applicableDrugId, applicableDrugNames,
                parseDate(publishDate, "publishDate"), parseDate(revisionDate, "revisionDate"),
                version, rawText));
    }

    @Operation(summary = "查询可用于 RAG 文档的启用知识来源")
    @GetMapping("/sources")
    public ApiResponse<java.util.List<RagViews.SourceOption>> sources() {
        return ApiResponse.ok(documentService.listSources());
    }

    @Operation(summary = "管理员分页查询 RAG 文档")
    @GetMapping("/documents")
    public ApiResponse<PageView<RagViews.DocumentSummary>> list(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String reviewStatus,
            @RequestParam(required = false) String docType,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int size) {
        return ApiResponse.ok(documentService.list(keyword, reviewStatus, docType, page, size));
    }

    @Operation(summary = "RAG 文档详情（分段与向量元数据）")
    @GetMapping("/documents/{documentId}")
    public ApiResponse<RagViews.DocumentDetail> detail(@PathVariable Long documentId) {
        return ApiResponse.ok(documentService.detail(documentId));
    }

    @Operation(summary = "审核 RAG 文档；通过时自动补齐当前 Embedding 模型向量")
    @PutMapping("/documents/{documentId}/review")
    public ApiResponse<RagViews.DocumentDetail> review(@PathVariable Long documentId,
                                                       @Valid @RequestBody RagReviewRequest request) {
        return ApiResponse.ok(documentService.review(documentId, request.reviewStatus(),
                request.comment(), SecurityUtils.currentUser().userId()));
    }

    @Operation(summary = "停用 RAG 文档（软删除，保留追溯信息）")
    @DeleteMapping("/documents/{documentId}")
    public ApiResponse<Void> disable(@PathVariable Long documentId) {
        documentService.disable(documentId);
        return ApiResponse.ok();
    }

    @Operation(summary = "从已核验结构化药品知识生成 RAG 种子文档（非模型生成）")
    @PostMapping("/seed")
    public ApiResponse<RagViews.SeedResult> seed(@RequestParam(required = false) String version) {
        return ApiResponse.ok(seedService.seed(version));
    }

    @Operation(summary = "按当前 Embedding 模型重建全部文档向量")
    @PostMapping("/reindex")
    public ApiResponse<RagViews.ReindexResult> reindex() {
        return ApiResponse.ok(documentService.reindexAll());
    }

    private LocalDate parseDate(String value, String field) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return LocalDate.parse(value.trim());
        } catch (DateTimeParseException ex) {
            throw new BizException(ErrorCode.VALIDATION, field + " 日期格式应为 yyyy-MM-dd");
        }
    }
}
