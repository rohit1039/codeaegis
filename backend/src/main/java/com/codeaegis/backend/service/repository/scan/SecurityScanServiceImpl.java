package com.codeaegis.backend.service.repository.scan;

import com.codeaegis.backend.dto.RepositoryDTO;
import com.codeaegis.backend.dto.security.request.SecurityScanRequest;
import com.codeaegis.backend.dto.security.response.SecurityScanResponse;
import com.codeaegis.backend.entity.ScanStatus;
import com.codeaegis.backend.entity.SecurityScan;
import com.codeaegis.backend.entity.SeverityLevel;
import com.codeaegis.backend.entity.VulnerabilityDetails;
import com.codeaegis.backend.exception.NotFoundException;
import com.codeaegis.backend.repository.SecurityScanRepository;
import com.codeaegis.backend.service.repository.RepositoryService;
import com.codeaegis.backend.service.user.UserService;
import com.codeaegis.backend.util.github.TrivyProcessRunner;
import com.codeaegis.backend.util.github.TrivyReportParser;
import java.nio.file.Path;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@Service
@Slf4j
public class SecurityScanServiceImpl implements SecurityScanService {

    private final SecurityScanRepository securityScanRepository;
    private final RepositoryService repositoryService;
    private final UserService userService;
    private final TrivyReportParser trivyReportParser;
    private final TrivyProcessRunner trivyProcessRunner;
    private final TransactionTemplate transactionTemplate;

    public SecurityScanServiceImpl(SecurityScanRepository securityScanRepository, RepositoryService repositoryService,
                                   UserService userService, TrivyReportParser trivyReportParser, TrivyProcessRunner trivyProcessRunner,
                                   PlatformTransactionManager transactionManager) {
        this.securityScanRepository = securityScanRepository;
        this.repositoryService = repositoryService;
        this.userService = userService;
        this.trivyReportParser = trivyReportParser;
        this.trivyProcessRunner = trivyProcessRunner;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
    }

    @Override
    public SecurityScanResponse startScanning(UUID repositoryId, UUID userId, SecurityScanRequest securityScanRequest) {

        RepositoryDTO repositoryDTO = this.repositoryService.findById(repositoryId, userId);

        String branchName = securityScanRequest != null ? securityScanRequest.branchName() : null;

        if (branchName == null || branchName.isBlank()) {
            branchName = repositoryDTO.defaultBranch();
        }

        if (branchName == null || branchName.isBlank()) {
            throw new NotFoundException("No valid branch available for scanning.");
        }

        SecurityScan securityScan = SecurityScan.builder().userId(userId).repositoryId(repositoryId).branchName(branchName)
                                                .status(ScanStatus.QUEUED).createdAt(Instant.now()).build();

        SecurityScan savedScan = this.securityScanRepository.save(securityScan);

        log.info("Security scan queued. Scan ID: {}, Repository ID: {}", savedScan.getId(), repositoryId);

        return this.toResponse(savedScan, List.of());
    }

    @Override
    @Async("securityScanExecutor")
    public void scanAsync(UUID scanId, SeverityLevel severityLevel) {

        try {
            if (severityLevel == null) {
                severityLevel = SeverityLevel.MEDIUM;

                log.info("Using default severity level: {}", severityLevel);
            }
            this.doScan(scanId, severityLevel);

        } catch (Exception exception) {

            log.error("Trivy scan failed. Scan ID: {}", scanId, exception);

            try {
                markFailed(scanId, exception.getMessage());
            } catch (Exception persistenceException) {
                log.error("Could not persist failed scan. Scan ID: {}", scanId, persistenceException);
            }
        }
    }

    private void doScan(UUID scanId, SeverityLevel severityLevel) throws Exception {

        // Phase 1: Prepare repository.
        updateProgress(scanId, ScanStatus.PREPARING_REPOSITORY);

        SecurityScan scan = getScan(scanId);

        String githubToken = userService.decryptAccessToken(userService.findByUserId(scan.getUserId()));

        RepositoryDTO repositoryDTO = repositoryService.findById(scan.getRepositoryId(), scan.getUserId());

        // Phase 2: Repository retrieval and Trivy execution.
        updateProgress(scanId, ScanStatus.CLONING_REPOSITORY);

        updateProgress(scanId, ScanStatus.RUNNING_TRIVY);

        Path reportPath = trivyProcessRunner.scan(scanId, repositoryDTO.htmlUrl(), scan.getBranchName(), severityLevel, githubToken);

        // Phase 3: Parse report.
        updateProgress(scanId, ScanStatus.PARSING_REPORT);

        SecurityScanResponse scanResponse = toResponse(scan, List.of());

        SecurityScanResponse parsedResponse = trivyReportParser.parse(reportPath, scanResponse);

        // Phase 4: Save findings.
        updateProgress(scanId, ScanStatus.SAVING_RESULTS);

        markCompleted(scanId, parsedResponse);

        log.info("Security scan completed successfully. Scan ID: {}", scanId);
    }

    private void updateProgress(UUID scanId, ScanStatus status) {

        this.transactionTemplate.executeWithoutResult(transactionStatus -> {

            SecurityScan scan = getScan(scanId);

            if (scan.getStatus() == ScanStatus.COMPLETED || scan.getStatus() == ScanStatus.FAILED) {
                return;
            }

            scan.setStatus(status);

            if (scan.getStartedAt() == null) {
                scan.setStartedAt(Instant.now());
            }
            this.securityScanRepository.save(scan);
        });

        log.info("Security scan progress updated. Scan ID: {}, Status: {}", scanId, status);
    }

    private SecurityScan getScan(UUID scanId) {

        return this.securityScanRepository.findById(scanId).orElseThrow(() -> new NotFoundException("Security scan not found: " + scanId));
    }

    private void markCompleted(UUID scanId, SecurityScanResponse parsedResponse) {

        transactionTemplate.execute(transactionStatus -> {

            SecurityScan scan = getScan(scanId);

            // Access the lazy collection inside the transaction.
            scan.getVulnerabilities().clear();

            List<VulnerabilityDetails> vulnerabilities = parsedResponse.vulnerabilities();

            if (vulnerabilities != null) {

                for (VulnerabilityDetails vulnerability : vulnerabilities) {

                    if (vulnerability != null) {
                        scan.addVulnerability(vulnerability);
                    }
                }
            }
            scan.setCriticalCount(parsedResponse.criticalCount());
            scan.setHighCount(parsedResponse.highCount());
            scan.setMediumCount(parsedResponse.mediumCount());
            scan.setLowCount(parsedResponse.lowCount());

            // Complete scan.
            scan.setStatus(ScanStatus.COMPLETED);
            scan.setCompletedAt(Instant.now());
            scan.setErrorMessage(null);

            SecurityScan savedScan = securityScanRepository.save(scan);

            log.info("Security scan completed. Scan ID: {}, Vulnerabilities: {}", scanId, vulnerabilities != null ? vulnerabilities.size() : 0);

            // Map while Hibernate session is still active.
            List<VulnerabilityDetails> savedVulnerabilities = List.copyOf(savedScan.getVulnerabilities());

            return toResponse(savedScan, savedVulnerabilities);
        });
    }

    private void markFailed(UUID scanId, String errorMessage) {

        transactionTemplate.execute(transactionStatus -> {

            SecurityScan scan = getScan(scanId);

            scan.setStatus(ScanStatus.FAILED);

            String message = errorMessage == null || errorMessage.isBlank() ? "Trivy scan failed." : errorMessage;

            if (message.length() > 2000) {
                message = message.substring(0, 2000);
            }

            scan.setErrorMessage(message);
            scan.setCompletedAt(Instant.now());

            SecurityScan savedScan = securityScanRepository.save(scan);

            log.error("Security scan failed. Scan ID: {}, Reason: {}", scanId, message);

            return toResponse(savedScan, savedScan.getVulnerabilities());
        });
    }

    @Override
    @Transactional(readOnly = true)
    public SecurityScanResponse getScanResponse(UUID repositoryId, UUID scanId, UUID userId) {

        SecurityScan scan = securityScanRepository.findByIdAndRepositoryIdAndUserId(scanId, repositoryId, userId)
                                                  .orElseThrow(() -> new NotFoundException("Security scan not found: " + scanId));

        List<VulnerabilityDetails> vulnerabilities = scan.getVulnerabilities().stream()
                                                         .collect(Collectors.toMap(VulnerabilityDetails::getVulnerabilityId,
                                                                                   Function.identity(), (existing, _) -> existing, LinkedHashMap::new))
                                                         .values()
                                                         .stream()
                                                         .toList();

        return toResponse(scan, vulnerabilities);
    }

    @Override
    public List<SecurityScanResponse> getCompleteScanReport() {

        List<SecurityScan> securityScans = securityScanRepository.findByStatus(ScanStatus.COMPLETED);

        return securityScans.stream().map(scan -> {
            List<VulnerabilityDetails> uniqueVulnerabilities =
                    scan.getVulnerabilities().stream()
                        .collect(Collectors.toMap(VulnerabilityDetails::getVulnerabilityId,
                                                  Function.identity(), (existing, _) -> existing, LinkedHashMap::new))
                        .values()
                        .stream()
                        .toList();
            return toResponse(scan, uniqueVulnerabilities);
        }).toList();
    }

    private SecurityScanResponse toResponse(SecurityScan scan, List<VulnerabilityDetails> vulnerabilities) {

        return new SecurityScanResponse(scan.getId(), scan.getRepositoryId(), scan.getBranchName(), scan.getStatus(),
                                        vulnerabilities, scan.getCriticalCount(), scan.getHighCount(), scan.getMediumCount(),
                                        scan.getLowCount(), scan.getErrorMessage(), scan.getCreatedAt(), scan.getStartedAt(),
                                        scan.getCompletedAt());
    }
}