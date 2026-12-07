package com.codeaegis.backend.util.github;

import com.codeaegis.backend.entity.SeverityLevel;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import lombok.extern.slf4j.Slf4j;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
@Slf4j
public class TrivyProcessRunner {

    @Value("${codeaegis.trivy.executable}")
    private String trivyExecutable;

    @Value("${codeaegis.trivy.report-directory}")
    private String reportDirectory;

    @Value("${codeaegis.trivy.timeout:30m}")
    private java.time.Duration timeout;

    @Value("${codeaegis.trivy.parallel:2}")
    private int parallel;

    public Path scan(UUID scanId, String repositoryUrl, String branchName, SeverityLevel severityLevel,
                     String githubToken) {

        try {
            Path scanDirectory = Path.of(reportDirectory).resolve(scanId.toString()).toAbsolutePath().normalize();

            Files.createDirectories(scanDirectory);

            Path reportPath = scanDirectory.resolve("report.json");
            Path logPath = scanDirectory.resolve("trivy.log");

            List<String> command = new ArrayList<>(
                    List.of(trivyExecutable, "repo", "--branch", branchName, "--scanners",
                            "vuln,misconfig,secret,license", "--severity", resolveSeverity(severityLevel),
                            "--offline-scan", "--parallel", String.valueOf(Math.max(1, parallel)), "--format", "json",
                            "--output", reportPath.toString(), "--exit-code", "0", repositoryUrl));

            log.info("Starting Trivy scan. Scan ID: {}, Branch: {}, Parallelism: {}", scanId, branchName, parallel);

            ProcessBuilder processBuilder = new ProcessBuilder(command);

            processBuilder.redirectErrorStream(true);
            processBuilder.redirectOutput(logPath.toFile());

            processBuilder.environment().remove("GITHUB_TOKEN");

            if (githubToken != null && !githubToken.isBlank()) {
                processBuilder.environment().put("GITHUB_TOKEN", githubToken);
            }

            Process process = processBuilder.start();

            boolean completed = process.waitFor(timeout.toMillis(), TimeUnit.MILLISECONDS);

            if (!completed) {
                process.destroyForcibly();
                process.waitFor();

                throw new RuntimeException("Trivy scan timed out.");
            }

            if (process.exitValue() != 0) {
                throw new RuntimeException("Trivy execution failed. Check: " + logPath);
            }

            if (!Files.exists(reportPath) || Files.size(reportPath) == 0) {
                throw new RuntimeException("Trivy JSON report was not generated.");
            }

            log.info("Trivy scan completed. Scan ID: {}, Report: {}", scanId, reportPath);

            return reportPath;

        } catch (InterruptedException exception) {

            Thread.currentThread().interrupt();

            throw new RuntimeException("Trivy execution interrupted.", exception);

        } catch (IOException exception) {

            throw new RuntimeException("Unable to execute Trivy.", exception);
        }
    }

    private String resolveSeverity(SeverityLevel severityLevel) {

        return switch (severityLevel) {
            case LOW -> "LOW,MEDIUM,HIGH,CRITICAL";
            case MEDIUM -> "MEDIUM,HIGH,CRITICAL";
            case HIGH -> "HIGH,CRITICAL";
            case CRITICAL -> "CRITICAL";
        };
    }
}
