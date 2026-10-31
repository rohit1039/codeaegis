package com.codeaegis.backend.service.index;

import com.codeaegis.backend.entity.IndexStatus;
import com.codeaegis.backend.entity.Repository;

import java.util.UUID;
import java.util.concurrent.CompletableFuture;

public interface IndexService {

    Repository startIndexing(UUID repoId, UUID userId);

    void indexAsync(UUID repoId, UUID userId);

    void updateProgress(UUID repoId, int total, int processed, int chunks, IndexStatus status, String error);

    void markReady(UUID repoId, int totalFiles, int processedFiles, int totalChunks, String fullName);

    void markFailed(UUID repoId, String message);
}