package com.allergyllm.platform.kg.importer;

import com.allergyllm.platform.common.ApiResponse;
import com.allergyllm.platform.common.PageView;
import com.allergyllm.platform.common.BizException;
import com.allergyllm.platform.common.ErrorCode;
import com.allergyllm.platform.kg.dto.KnowledgeViews;
import com.allergyllm.platform.security.SecurityUtils;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

@RestController
@RequestMapping("/api/admin/knowledge/import")
public class KnowledgeImportController {

    private static final long MAX_FILE_SIZE = 10 * 1024 * 1024L;

    private final KnowledgeImportService importService;

    public KnowledgeImportController(KnowledgeImportService importService) {
        this.importService = importService;
    }

    @Operation(summary = "导入知识数据（CSV/XLSX/XLS；先校验后单事务写入）")
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ApiResponse<KnowledgeViews.ImportBatchView> importFile(
            @RequestParam("file") MultipartFile file,
            @RequestParam(defaultValue = "GRAPH") String type) {
        if (file == null || file.isEmpty()) {
            throw new BizException(ErrorCode.VALIDATION, "请上传 CSV 或 Excel 文件");
        }
        if (file.getSize() > MAX_FILE_SIZE) {
            throw new BizException(ErrorCode.VALIDATION, "文件不能超过 10 MB");
        }
        try {
            return ApiResponse.ok(importService.importBytes(file.getBytes(), file.getOriginalFilename(),
                    ImportType.from(type), SecurityUtils.currentUser().userId()));
        } catch (IOException ex) {
            throw new BizException(ErrorCode.VALIDATION, "读取上传文件失败");
        }
    }

    @Operation(summary = "分页查询导入批次队列（可按状态/类型筛选）")
    @GetMapping("/batches")
    public ApiResponse<PageView<KnowledgeViews.ImportBatchSummaryView>> listBatches(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String type,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(importService.listBatches(status, type, page, size));
    }

    @Operation(summary = "重试失败批次（使用上次上传的原始文件重新校验并导入）")
    @PostMapping("/batches/{batchId}/retry")
    public ApiResponse<KnowledgeViews.ImportBatchView> retry(@PathVariable Long batchId) {
        return ApiResponse.ok(importService.retryBatch(
                SecurityUtils.currentUser().userId(), batchId));
    }

    @Operation(summary = "查询导入批次与错误明细")
    @GetMapping("/batches/{batchId}")
    public ApiResponse<KnowledgeViews.ImportBatchView> getBatch(@PathVariable Long batchId) {
        return ApiResponse.ok(importService.getBatch(batchId));
    }

    @Operation(summary = "导出导入错误 CSV")
    @GetMapping(value = "/batches/{batchId}/errors.csv", produces = "text/csv;charset=UTF-8")
    public ResponseEntity<byte[]> errors(@PathVariable Long batchId) {
        String csv = importService.errorsCsv(batchId);
        byte[] body = ("\uFEFF" + csv).getBytes(StandardCharsets.UTF_8);
        return ResponseEntity.ok()
                .header("Content-Disposition",
                        "attachment; filename=\"knowledge-import-" + batchId + "-errors.csv\"")
                .contentType(MediaType.parseMediaType("text/csv;charset=UTF-8"))
                .body(body);
    }
}
