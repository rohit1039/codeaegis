package com.codeaegis.backend.repository;

import com.codeaegis.backend.entity.ScanStatus;
import com.codeaegis.backend.entity.SecurityScan;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SecurityScanRepository extends JpaRepository<SecurityScan, UUID> {

    Optional<SecurityScan> findByIdAndRepositoryIdAndUserId(UUID id, UUID repositoryId, UUID userId);

    @EntityGraph(attributePaths = "vulnerabilities")
    List<SecurityScan> findByStatus(ScanStatus status);
}