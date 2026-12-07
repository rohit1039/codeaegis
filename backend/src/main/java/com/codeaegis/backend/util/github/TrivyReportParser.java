
package com.codeaegis.backend.util.github;

import com.codeaegis.backend.dto.security.response.SecurityScanResponse;
import com.codeaegis.backend.entity.SeverityLevel;
import com.codeaegis.backend.entity.VulnerabilityDetails;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Slf4j
public class TrivyReportParser {

    private final ObjectMapper objectMapper;

    /**
     * Parses the Trivy JSON report and maps all findings
     * into SecurityScanResponse.
     */
    public SecurityScanResponse parse(
            Path reportPath,
            SecurityScanResponse securityScanResponse
                                     ) throws IOException {

        if (reportPath == null || Files.notExists(reportPath)) {
            throw new IOException("Trivy report does not exist: " + reportPath);
        }

        if (!Files.isRegularFile(reportPath) || !Files.isReadable(reportPath)) {
            throw new IOException("Trivy report is not a readable file: " + reportPath);
        }

        if (securityScanResponse == null) {
            throw new IllegalArgumentException("SecurityScanResponse cannot be null.");
        }

        JsonNode root = objectMapper.readTree(reportPath.toFile());

        if (root == null || !root.isObject()) {
            throw new IOException("Invalid Trivy JSON report.");
        }

        JsonNode results = root.get("Results");

        ScanSummary summary = new ScanSummary();
        List<VulnerabilityDetails> vulnerabilities = new ArrayList<>();

        if (results != null && !results.isNull()) {

            if (!results.isArray()) {
                throw new IOException("Invalid Trivy report: Results must be an array.");
            }

            for (JsonNode result : results) {

                if (!result.isObject()) {
                    continue;
                }

                // Process vulnerabilities
                processFindings(
                        result.get("Vulnerabilities"),
                        "Vulnerabilities",
                        summary,
                        vulnerabilities
                               );

                // Process misconfigurations
                processFindings(
                        result.get("Misconfigurations"),
                        "Misconfigurations",
                        summary,
                        null
                               );

                // Process secrets
                processFindings(
                        result.get("Secrets"),
                        "Secrets",
                        summary,
                        null
                               );
            }
        }

        SeverityLevel severityLevel = toSeverityLevel(summary.highestSeverity);

        log.info(
                "Trivy report parsed. Critical: {}, High: {}, Medium: {}, Low: {}, Severity: {}, Vulnerabilities: {}",
                summary.criticalCount,
                summary.highCount,
                summary.mediumCount,
                summary.lowCount,
                severityLevel,
                vulnerabilities.size()
                );

        return new SecurityScanResponse(
                securityScanResponse.id(),
                securityScanResponse.repositoryId(),
                securityScanResponse.branchName(),
                securityScanResponse.status(),
                vulnerabilities,
                summary.criticalCount,
                summary.highCount,
                summary.mediumCount,
                summary.lowCount,
                securityScanResponse.errorMessage(),
                securityScanResponse.createdAt(),
                securityScanResponse.startedAt(),
                securityScanResponse.completedAt()
        );
    }

    /**
     * Processes each finding once to calculate severity counts,
     * identify the highest severity, and optionally map vulnerabilities.
     */
    private void processFindings(
            JsonNode findings,
            String findingType,
            ScanSummary summary,
            List<VulnerabilityDetails> vulnerabilities
                                ) throws IOException {

        if (findings == null || findings.isNull()) {
            return;
        }

        if (!findings.isArray()) {
            throw new IOException(
                    "Invalid Trivy report: " + findingType + " must be an array."
            );
        }

        for (JsonNode finding : findings) {

            if (!finding.isObject()) {
                continue;
            }

            String severity = getSeverity(finding);

            summary.record(severity);

            if (severityRank(severity) == 0) {
                log.debug("Ignoring unsupported severity: {}", severity);
            }

            // Map only actual vulnerability findings
            if (vulnerabilities != null) {
                vulnerabilities.add(mapVulnerability(finding, severity));
            }
        }
    }

    /**
     * Maps a Trivy vulnerability finding into VulnerabilityDetails.
     */
    private VulnerabilityDetails mapVulnerability(
            JsonNode finding,
            String severity
                                                 ) {

        return VulnerabilityDetails.builder()
                                   .vulnerabilityId(getText(finding, "VulnerabilityID"))
                                   .packageName(getText(finding, "PkgName"))
                                   .installedVersion(getText(finding, "InstalledVersion"))
                                   .fixedVersion(getText(finding, "FixedVersion"))
                                   .description(getText(finding, "Description"))
                                   .cweIds(extractCweIds(finding))
                                   .severityLevel(toSeverityLevel(severity))
                                   .build();
    }

    /**
     * Extracts severity from a finding.
     */
    private String getSeverity(JsonNode finding) {

        if (finding == null || !finding.isObject()) {
            return "";
        }

        JsonNode severityNode = finding.get("Severity");

        if (severityNode == null || !severityNode.isTextual()) {
            return "";
        }

        return severityNode.asText().trim().toUpperCase(Locale.ROOT);
    }

    /**
     * Converts Trivy severity into SeverityLevel.
     */
    private SeverityLevel toSeverityLevel(String severity) {

        try {
            return SeverityLevel.valueOf(severity);
        } catch (IllegalArgumentException | NullPointerException exception) {
            return null;
        }
    }

    /**
     * Returns the numeric rank of a severity.
     */
    private static int severityRank(String severity) {

        if (severity == null) {
            return 0;
        }

        return switch (severity) {
            case "CRITICAL" -> 4;
            case "HIGH" -> 3;
            case "MEDIUM" -> 2;
            case "LOW" -> 1;
            default -> 0;
        };
    }

    /**
     * Extracts unique CWE IDs and stores them as comma-separated strings.
     * LinkedHashSet removes duplicates while preserving insertion order.
     */
    private String extractCweIds(JsonNode vulnerability) {

        if (vulnerability == null) {
            return null;
        }

        JsonNode cweNodes = vulnerability.path("CweIDs");

        if (!cweNodes.isArray() || cweNodes.isEmpty()) {
            return null;
        }

        Set<String> cweIds = new LinkedHashSet<>();

        for (JsonNode cwe : cweNodes) {

            if (cwe.isTextual()) {
                String cweId = cwe.asText().trim();

                if (!cweId.isBlank()) {
                    cweIds.add(cweId);
                }
            }
        }

        return cweIds.isEmpty() ? null : String.join(",", cweIds);
    }

    /**
     * Safely extracts a textual property.
     */
    private String getText(JsonNode node, String fieldName) {

        if (node == null) {
            return null;
        }

        JsonNode value = node.get(fieldName);

        return value == null || value.isNull() ? null : value.asText();
    }

    /**
     * Maintains vulnerability summary counts and highest severity.
     */
    private static final class ScanSummary {

        private int criticalCount;
        private int highCount;
        private int mediumCount;
        private int lowCount;

        private String highestSeverity;
        private int highestSeverityRank;

        private void record(String severity) {

            switch (severity) {
                case "CRITICAL" -> criticalCount++;
                case "HIGH" -> highCount++;
                case "MEDIUM" -> mediumCount++;
                case "LOW" -> lowCount++;
                default -> {
                    // Unsupported severity.
                }
            }

            int rank = severityRank(severity);

            if (rank > highestSeverityRank) {
                highestSeverity = severity;
                highestSeverityRank = rank;
            }
        }
    }
}