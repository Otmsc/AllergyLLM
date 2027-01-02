package com.allergyllm.platform.knowledge;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 拍照识药配置（DEC-104）。
 * OCR 命令模板中的 {file} 会替换为临时图片路径，stdout 输出 UTF-8 文本；
 * 未配置时自动降级为「提示手动输入」，不影响药品查询与规则筛查主链路。
 */
@Data
@Component
@ConfigurationProperties(prefix = "app.drug-recognize")
public class DrugRecognizeProperties {

    /** 是否启用本地 OCR 识别（默认开启，但 command 为空时等价于未配置）。 */
    private boolean ocrEnabled = true;

    /** 外部 OCR 命令模板，例如：python scripts/ocr_image.py {file} */
    private String ocrCommand = "";

    /** OCR 超时时间（毫秒）。 */
    private int ocrTimeoutMs = 30_000;

    /** 是否调用 LLM 视觉模型（需要网关支持 vision 模型，默认关闭）。 */
    private boolean llmVisionEnabled = false;

    /** LLM 视觉模型名，为空时回退 LLM_MODEL。 */
    private String llmVisionModel = "";

    /** 候选药品最多返回条数。 */
    private int maxCandidates = 3;

    /** 原图临时落地目录（识别后立即删除）。 */
    private String tempDir = "data/drug-scan";

    /** 原图保留分钟数（0 表示识别后即删；>0 时供同一作业重试）。 */
    private int imageRetainMinutes = 0;

    /** 单张图片最大字节数（默认 5MB）。 */
    private long maxImageBytes = 5 * 1024 * 1024L;
}
