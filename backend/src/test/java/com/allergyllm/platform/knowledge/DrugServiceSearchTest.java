package com.allergyllm.platform.knowledge;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.allergyllm.platform.common.PageView;
import com.allergyllm.platform.knowledge.dto.DrugSummaryView;
import com.allergyllm.platform.mapper.DrugAliasMapper;
import com.allergyllm.platform.mapper.DrugIngredientMapper;
import com.allergyllm.platform.mapper.DrugMapper;
import com.allergyllm.platform.mapper.DrugSourceMapper;
import com.allergyllm.platform.mapper.IngredientMapper;
import com.allergyllm.platform.mapper.KnowledgeSourceMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * DEC-076 外部评审整改回归：用户端药品搜索只查本地库，未命中直接返回空页，
 * 不触发任何外部抓取（DrugService 不再依赖 DrugIngestionService / ExternalDrugFetcher）。
 */
@ExtendWith(MockitoExtension.class)
class DrugServiceSearchTest {

    @Mock private DrugMapper drugMapper;
    @Mock private DrugAliasMapper drugAliasMapper;
    @Mock private DrugIngredientMapper drugIngredientMapper;
    @Mock private IngredientMapper ingredientMapper;
    @Mock private DrugSourceMapper drugSourceMapper;
    @Mock private KnowledgeSourceMapper knowledgeSourceMapper;

    @Test
    void searchMissShouldReturnEmptyWithoutExternalFetch() {
        DrugService service = new DrugService(drugMapper, drugAliasMapper, drugIngredientMapper,
                ingredientMapper, drugSourceMapper, knowledgeSourceMapper);
        IPage<Drug> emptyPage = new Page<>(1, 10);
        emptyPage.setRecords(List.of());
        when(drugAliasMapper.selectList(any())).thenReturn(List.of());
        when(drugMapper.selectPage(any(), any())).thenReturn(emptyPage);

        PageView<DrugSummaryView> result = service.search("不存在的药名XYZ", 1, 10);

        assertThat(result.items()).isEmpty();
        assertThat(result.total()).isZero();
        verify(drugMapper).selectPage(any(), any());
        // 仅本地两张表被查询（drug_alias + drug），不涉及任何外部回填组件
        verify(drugAliasMapper).selectList(any());
    }
}
