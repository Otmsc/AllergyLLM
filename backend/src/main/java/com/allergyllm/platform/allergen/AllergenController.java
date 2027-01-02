package com.allergyllm.platform.allergen;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.allergyllm.platform.common.ApiResponse;
import com.allergyllm.platform.mapper.AllergenMapper;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/allergens")
public class AllergenController {

    private final AllergenMapper allergenMapper;

    public AllergenController(AllergenMapper allergenMapper) {
        this.allergenMapper = allergenMapper;
    }

    @Operation(summary = "查询启用状态的过敏原")
    @GetMapping
    public ApiResponse<List<AllergenView>> list(@RequestParam(required = false) String keyword) {
        String kw = keyword == null ? null : keyword.trim();
        List<Allergen> list = allergenMapper.selectList(Wrappers.<Allergen>lambdaQuery()
                .eq(Allergen::getRecordStatus, 1)
                .and(kw != null && !kw.isEmpty(),
                        wrapper -> wrapper.like(Allergen::getStandardName, kw))
                .orderByAsc(Allergen::getAllergenId));
        return ApiResponse.ok(list.stream().map(AllergenView::from).toList());
    }
}
