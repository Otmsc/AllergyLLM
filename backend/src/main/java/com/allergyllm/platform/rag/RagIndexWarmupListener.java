package com.allergyllm.platform.rag;

import com.allergyllm.platform.rag.retrieval.Bm25Retriever;
import com.allergyllm.platform.rag.retrieval.VectorRetriever;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * 启动预热：应用就绪后在守护线程里构建 BM25 索引与向量快照，首个用户查询不再
 * 承担全量重建耗时。预热失败只记录日志，不影响服务启动（首查会按旧逻辑懒构建）。
 */
@Component
public class RagIndexWarmupListener {

    private static final Logger log = LoggerFactory.getLogger(RagIndexWarmupListener.class);

    private final Bm25Retriever bm25Retriever;
    private final VectorRetriever vectorRetriever;
    private final RagProperties properties;

    public RagIndexWarmupListener(Bm25Retriever bm25Retriever, VectorRetriever vectorRetriever,
                                  RagProperties properties) {
        this.bm25Retriever = bm25Retriever;
        this.vectorRetriever = vectorRetriever;
        this.properties = properties;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void onReady() {
        if (!properties.isWarmupEnabled()) {
            log.info("RAG 索引启动预热已关闭（app.rag.warmup-enabled=false）");
            return;
        }
        Thread worker = new Thread(this::warmupQuietly, "rag-index-warmup");
        worker.setDaemon(true);
        worker.start();
    }

    void warmupQuietly() {
        try {
            bm25Retriever.warmup();
        } catch (Exception ex) {
            log.warn("BM25 索引启动预热失败，首个查询将按需构建：{}", ex.getMessage());
        }
        try {
            vectorRetriever.warmup();
        } catch (Exception ex) {
            log.warn("向量快照启动预热失败，首个查询将按需构建：{}", ex.getMessage());
        }
    }
}
