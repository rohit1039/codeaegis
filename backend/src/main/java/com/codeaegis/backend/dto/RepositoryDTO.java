package com.codeaegis.backend.dto;

import com.codeaegis.backend.entity.IndexStatus;

import java.time.Instant;
import java.util.UUID;

public record RepositoryDTO(
        UUID id,
        Long gitHubRepoId,
        String owner,
        String name,
        String fullName,
        boolean isPrivate,
        String defaultBranch,
        String language,
        String htmlUrl,
        String description,
        IndexStatus indexStatus,
        Instant indexedAt,
        int chunkCount,
        int filesTotal,
        int filesProcessed,
        String errorMessage) {
}