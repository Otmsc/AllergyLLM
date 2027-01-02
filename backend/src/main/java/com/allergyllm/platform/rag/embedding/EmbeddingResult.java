package com.allergyllm.platform.rag.embedding;

public record EmbeddingResult(float[] vector, String model, String version, int dimension,
                              String provider, boolean fallback) {
}
