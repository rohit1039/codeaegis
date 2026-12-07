package com.codeaegis.backend.dto.security.request;

import com.codeaegis.backend.entity.SeverityLevel;

public record SecurityScanRequest(String branchName, SeverityLevel severityLevel) {
}