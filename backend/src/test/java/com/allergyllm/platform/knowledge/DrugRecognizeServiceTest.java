package com.allergyllm.platform.knowledge;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.allergyllm.platform.common.BizException;
import com.allergyllm.platform.knowledge.dto.DrugRecognizeView;
import com.allergyllm.platform.llm.LlmProperties;
import com.allergyllm.platform.mapper.DrugAliasMapper;
import com.allergyllm.platform.mapper.DrugImageJobMapper;
import com.allergyllm.platform.mapper.DrugMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

/** 拍照识药（DEC-104）：候选匹配、无 OCR 时明确提示、图片校验、确认归属。 */
@ExtendWith(MockitoExtension.class)
class DrugRecognizeServiceTest {

    @Mock
    DrugImageJobMapper jobMapper;
    @Mock
    DrugMapper drugMapper;
    @Mock
    DrugAliasMapper drugAliasMapper;

    DrugRecognizeService service;
    DrugRecognizeProperties props;

    @BeforeEach
    void setUp() {
        props = new DrugRecognizeProperties();
        props.setOcrEnabled(false);
        props.setOcrCommand("");
        LlmProperties llm = new LlmProperties();
        service = new DrugRecognizeService(jobMapper, drugMapper, drugAliasMapper, props, llm, new ObjectMapper());
        lenient().when(jobMapper.insert(any(DrugImageJob.class))).thenReturn(1);
    }

    private Drug drug(long id, String generic, String brand, String full, String approval) {
        Drug d = new Drug();
        d.setDrugId(id);
        d.setGenericName(generic);
        d.setBrandName(brand);
        d.setFullName(full);
        d.setApprovalNo(approval);
        d.setDosageForm("胶囊");
        d.setStrength("0.25g");
        d.setDrugStatus(1);
        return d;
    }

    @Test
    void 通用名出现在OCR文本中时命中候选() throws Exception {
        Drug d1 = drug(100L, "阿莫西林胶囊", "阿莫仙", "阿莫西林胶囊(阿莫仙)", null);
        Drug d2 = drug(101L, "头孢克肟分散片", "世福素", "头孢克肟分散片", null);
        when(drugMapper.selectList(any())).thenReturn(List.of(d1, d2));
        when(drugAliasMapper.selectList(any())).thenReturn(List.of());

        List<DrugRecognizeView.Candidate> out = service.matchCandidates(
                "阿莫西林胶囊 0.25g 珠海联邦制药 国药准字H20051234");

        assertThat(out).hasSize(1);
        assertThat(out.get(0).drugId()).isEqualTo(100L);
        assertThat(out.get(0).hitTerm()).isEqualTo("阿莫西林胶囊");
        assertThat(out.get(0).score()).isGreaterThanOrEqualTo(60);
    }

    @Test
    void 商品名或批准文号命中也可作为候选() throws Exception {
        Drug d1 = drug(100L, "阿莫西林胶囊", "阿莫仙", "阿莫西林胶囊(阿莫仙)", "国药准字H20051234");
        when(drugMapper.selectList(any())).thenReturn(List.of(d1));
        when(drugAliasMapper.selectList(any())).thenReturn(List.of());

        assertThat(service.matchCandidates("品牌 阿莫仙 规格 0.25g")).hasSize(1);
    }

    @Test
    void OCR文本为空时返回空候选() {
        assertThat(service.matchCandidates("   ")).isEmpty();
        assertThat(service.matchCandidates("国药准字")).isEmpty();
    }

    @Test
    void 非图片内容被拒绝() throws Exception {
        // 即使 Content-Type 改成 image/png，魔数不对也应拒绝
        MultipartFile spoof = org.mockito.Mockito.mock(MultipartFile.class);
        lenient().when(spoof.isEmpty()).thenReturn(false);
        lenient().when(spoof.getSize()).thenReturn(100L);
        lenient().when(spoof.getContentType()).thenReturn("image/png");
        lenient().when(spoof.getBytes()).thenReturn(new byte[]{1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12});

        assertThatThrownBy(() -> service.recognize(7L, spoof))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("仅支持 JPG / PNG / WebP");
    }

    @Test
    void 未配置OCR时给出明确提示且不抛出异常() throws Exception {
        MultipartFile img = org.mockito.Mockito.mock(MultipartFile.class);
        when(img.isEmpty()).thenReturn(false);
        when(img.getSize()).thenReturn(12L);
        when(img.getContentType()).thenReturn("image/jpeg");
        byte[] jpeg = new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 0, 0, 0, 0, 0, 0, 0, 0, 0};
        when(img.getBytes()).thenReturn(jpeg);

        DrugRecognizeView view = service.recognize(7L, img);

        assertThat(view.status()).isEqualTo("FAILED");
        assertThat(view.candidates()).isEmpty();
        assertThat(view.warning()).contains("未配置图片识别能力");
    }

    @Test
    void 历史识别记录返回候选并带出已确认药品名称() throws Exception {
        Drug d = drug(100L, "阿莫西林胶囊", "阿莫仙", "阿莫西林胶囊(阿莫仙)", null);
        DrugRecognizeView.Candidate c1 = DrugRecognizeView.Candidate.from(d, 60, "阿莫西林胶囊");
        ObjectMapper om = new ObjectMapper();
        DrugImageJob job = new DrugImageJob();
        job.setJobId(9L);
        job.setUserId(7L);
        job.setStatus("DONE");
        job.setProvider("OCR");
        job.setChosenDrugId(100L);
        job.setCreatedAt(java.time.LocalDateTime.now());
        job.setCandidatesJson(om.writeValueAsString(List.of(c1)));
        when(jobMapper.selectList(any())).thenReturn(List.of(job));

        List<DrugRecognizeView.HistoryItem> history = service.history(7L, 5);

        assertThat(history).hasSize(1);
        assertThat(history.get(0).jobId()).isEqualTo(9L);
        assertThat(history.get(0).chosenDrugName()).isEqualTo("阿莫西林胶囊");
        assertThat(history.get(0).candidateCount()).isEqualTo(1);
        assertThat(history.get(0).candidates()).extracting(DrugRecognizeView.Candidate::drugId)
                .containsExactly(100L);
    }

    @Test
    void 历史识别记录跳过无候选的作业() throws Exception {
        DrugImageJob empty = new DrugImageJob();
        empty.setJobId(8L);
        empty.setStatus("DONE");
        empty.setCandidatesJson("[]");
        DrugImageJob broken = new DrugImageJob();
        broken.setJobId(9L);
        broken.setStatus("DONE");
        broken.setCandidatesJson("not-json");
        when(jobMapper.selectList(any())).thenReturn(List.of(empty, broken));

        assertThat(service.history(7L, 5)).isEmpty();
    }
}
