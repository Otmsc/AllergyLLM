package com.allergyllm.platform.kg.importer;

import com.allergyllm.platform.kg.dto.KnowledgeViews;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;

/**
 * 命令行导入入口（可选）：
 * java -jar app.jar --spring.main.web-application-type=none \
 *   --app.knowledge.import-file=/path/knowledge.csv \
 *   --app.knowledge.import-type=GRAPH \
 *   --app.knowledge.import-operator=1
 */
@Component
public class KnowledgeImportRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(KnowledgeImportRunner.class);

    private final KnowledgeImportService importService;
    private final String file;
    private final String type;
    private final Long operatorId;

    public KnowledgeImportRunner(KnowledgeImportService importService,
                                 @Value("${app.knowledge.import-file:}") String file,
                                 @Value("${app.knowledge.import-type:GRAPH}") String type,
                                 @Value("${app.knowledge.import-operator:}") Long operatorId) {
        this.importService = importService;
        this.file = file;
        this.type = type;
        this.operatorId = operatorId;
    }

    @Override
    public void run(ApplicationArguments args) throws Exception {
        if (file == null || file.isBlank()) {
            return;
        }
        Path path = Path.of(file);
        if (!Files.isRegularFile(path)) {
            log.warn("知识导入文件不存在：{}", path);
            return;
        }
        byte[] bytes = Files.readAllBytes(path);
        KnowledgeViews.ImportBatchView result = importService.importBytes(bytes,
                Objects.requireNonNullElse(path.getFileName(), "knowledge").toString(),
                ImportType.from(type), operatorId);
        log.info("知识导入完成：batch={} status={} total={} success={} skipped={} failed={}",
                result.batchId(), result.status(), result.totalRows(), result.successRows(),
                result.skippedRows(), result.failedRows());
    }
}
