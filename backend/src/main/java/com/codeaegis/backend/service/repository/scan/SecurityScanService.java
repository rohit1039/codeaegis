package com.codeaegis.backend.service.repository.scan;

import com.codeaegis.backend.dto.security.request.SecurityScanRequest;
import com.codeaegis.backend.dto.security.response.SecurityScanResponse;

import com.codeaegis.backend.entity.SeverityLevel;
import java.util.List;
import java.util.UUID;

public interface SecurityScanService {

    SecurityScanResponse startScanning(UUID repositoryId, UUID userId, SecurityScanRequest securityScanRequest);

    void scanAsync(UUID scanId, SeverityLevel severityLevel);

    SecurityScanResponse getScanResponse(UUID repositoryId, UUID scanId, UUID userId);

    List<SecurityScanResponse> getCompleteScanReport();
}