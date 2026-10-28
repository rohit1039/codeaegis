package com.codeaegis.backend.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.codeaegis.backend.entity.Repository;
import org.springframework.data.jpa.repository.JpaRepository;

public interface GitHubRepository extends JpaRepository<Repository, UUID> {

    List<Repository> findByUserIdOrderByFullNameAsc(UUID userId);

    Optional<Repository> findByIdAndUserId(UUID id, UUID userId);

    Optional<Repository> findByUserIdAndGitHubRepoId(UUID userId, Long githubRepoId);

    List<Repository> findByUserId(UUID userId);
}