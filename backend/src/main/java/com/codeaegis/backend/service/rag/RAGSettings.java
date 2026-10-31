package com.codeaegis.backend.service.rag;

public final class RAGSettings {
    public static final int TOP_K_CHUNKS = 8;

    public static final long STREAM_TIMEOUT_MS = 180_000L;

    public static final String METADATA_REPO_ID = "repoId";

    private RAGSettings() {
    }
}