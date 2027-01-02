package com.allergyllm.platform.admin;

import com.allergyllm.platform.admin.dto.ExternalImportRequest;
import com.allergyllm.platform.admin.dto.ExternalImportResult;
import com.allergyllm.platform.admin.dto.ExternalPreviewView;
import com.allergyllm.platform.common.ApiResponse;
import com.allergyllm.platform.security.SecurityUtils;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 外部药品候选：仅管理端可用的只读预览 + 显式导入（默认关闭，需 app.knowledge.external-drug.enabled=true）。
 * 用户端查询链路不调用这里，也不做任何自动抓取。
 */
@RestController
@RequestMapping("/api/admin/knowledge/external")
public class AdminExternalDrugController {

    private final AdminKnowledgeService knowledgeService;

    public AdminExternalDrugController(AdminKnowledgeService knowledgeService) {
        this.knowledgeService = knowledgeService;
    }

    @Operation(summary = "预览外部候选药品（只读，不写库）")
    @GetMapping("/preview")
    public ApiResponse<ExternalPreviewView> preview(@RequestParam(required = false) String keyword) {
        return ApiResponse.ok(knowledgeService.previewExternalDrugs(keyword));
    }

    @Operation(summary = "显式导入外部候选药品（drugStatus=0 待审，写审计与来源）")
    @PostMapping("/import")
    public ApiResponse<ExternalImportResult> importDrug(@Valid @RequestBody ExternalImportRequest request) {
        return ApiResponse.ok(knowledgeService.importExternalDrug(
                SecurityUtils.currentUser().userId(), request));
    }
}
