package com.hnucm.allergy.rag.embedding;

public record EmbeddingResult(float[] vector, String model, String version, int dimension,
                              String provider, boolean fallback) {
}
