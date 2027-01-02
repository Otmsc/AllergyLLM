package com.allergyllm.platform.knowledge;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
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
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 常见药品列表：仅展示带图片的药品（排除空图/占位图），中文/本地药品优先排序。
 */
@ExtendWith(MockitoExtension.class)
class DrugServiceRegistryTest {

    @Mock private DrugMapper drugMapper;
    @Mock private DrugAliasMapper drugAliasMapper;
    @Mock private DrugIngredientMapper drugIngredientMapper;
    @Mock private IngredientMapper ingredientMapper;
    @Mock private DrugSourceMapper drugSourceMapper;
    @Mock private KnowledgeSourceMapper knowledgeSourceMapper;

    private DrugService service() {
        return new DrugService(drugMapper, drugAliasMapper, drugIngredientMapper, ingredientMapper,
                drugSourceMapper, knowledgeSourceMapper);
    }

    @Test
    @SuppressWarnings("unchecked")
    void registryShouldExcludeMissingImagesAndOrderChineseFirst() {
        Page<Drug> empty = new Page<>(1, 20);
        empty.setRecords(List.of());
        when(drugMapper.selectPage(any(), any())).thenReturn(empty);

        PageView<DrugSummaryView> view = service().registry(1, 20);

        assertThat(view.items()).isEmpty();
        ArgumentCaptor<Wrapper<Drug>> captor = ArgumentCaptor.forClass(Wrapper.class);
        verify(drugMapper).selectPage(any(), captor.capture());
        String sql = captor.getValue().getSqlSegment();
        assertThat(sql).contains("drug_status");
        assertThat(sql).contains("image_url IS NOT NULL");
        assertThat(sql).contains("TRIM(image_url) <> ''");
        assertThat(sql).contains("placeholder");
        assertThat(sql).contains("ORDER BY");
        assertThat(sql).contains("region_code = 'CN'");
        assertThat(sql).contains("created_at DESC");
    }

    @Test
    @SuppressWarnings("unchecked")
    void registryKeywordSearchKeepsSameFiltersAndOrdering() {
        Page<Drug> empty = new Page<>(1, 20);
        empty.setRecords(List.of());
        when(drugAliasMapper.selectList(any())).thenReturn(List.of());
        when(drugMapper.selectPage(any(), any())).thenReturn(empty);

        PageView<DrugSummaryView> view = service().registrySearch("阿莫西林", 1, 20);

        assertThat(view.items()).isEmpty();
        ArgumentCaptor<Wrapper<Drug>> captor = ArgumentCaptor.forClass(Wrapper.class);
        verify(drugMapper).selectPage(any(), captor.capture());
        String sql = captor.getValue().getSqlSegment();
        assertThat(sql).contains("image_url");
        assertThat(sql).contains("generic_name");
        assertThat(sql).contains("region_code = 'CN'");
        assertThat(sql).contains("ORDER BY");
        assertThat(sql).contains("created_at DESC");
    }
}
