package com.codeaegis.backend.dto.security.response;

import com.codeaegis.backend.entity.ScanStatus;
import com.codeaegis.backend.entity.VulnerabilityDetails;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record SecurityScanResponse(
        UUID id,
        UUID repositoryId,
        String branchName,
        ScanStatus status,
        List<VulnerabilityDetails> vulnerabilities,
        Integer criticalCount,
        Integer highCount,
        Integer mediumCount,
        Integer lowCount,
        String errorMessage,
        Instant createdAt,
        Instant startedAt,
        Instant completedAt
) {
}