package com.allergyllm.platform.rag.embedding;

import java.util.List;

public interface EmbeddingProvider {

    String name();

    String version();

    int dimension();

    float[] embed(String text);

    List<float[]> embedBatch(List<String> texts);
}
