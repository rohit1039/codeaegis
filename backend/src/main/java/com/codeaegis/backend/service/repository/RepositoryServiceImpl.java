package com.codeaegis.backend.service.repository;

import com.codeaegis.backend.dto.RepositoryDTO;
import com.codeaegis.backend.entity.Repository;
import com.codeaegis.backend.entity.User;
import com.codeaegis.backend.exception.NotFoundException;
import com.codeaegis.backend.repository.GitHubRepository;
import com.codeaegis.backend.service.github.GitHubClient;
import com.codeaegis.backend.service.user.UserService;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class RepositoryServiceImpl implements RepositoryService {

    private final GitHubRepository gitHubRepository;
    private final UserService userService;
    private final GitHubClient gitHubClient;

    private static Long toLong(Object value) {

        if (value == null) {
            throw new NotFoundException("GitHub repository Id is missing");
        }
        if (value instanceof Number number) {
            return number.longValue();
        }
        return Long.parseLong(String.valueOf(value));
    }

    @Override
    @Transactional
    public List<RepositoryDTO> syncAndListRepos(UUID userId) {

        User user = userService.findByUserId(userId);
        String token = userService.decryptAccessToken(user);

        List<Map<String, Object>> remoteRepos = gitHubClient.listUserRepos(token);

        if (remoteRepos == null) {
            throw new RuntimeException("Unable to fetch repositories from GitHub");
        }
        Set<Long> remoteRepoIds = new HashSet<>();
        List<Repository> saved = new ArrayList<>();

        for (Map<String, Object> remote : remoteRepos) {

            if (remote == null) {
                throw new RuntimeException("Invalid GitHub repository response");
            }

            if (Boolean.TRUE.equals(remote.get("fork"))) {
                continue;
            }

            Long githubRepoId = toLong(remote.get("id"));

            if (!remoteRepoIds.add(githubRepoId)) {
                continue;
            }

            Repository repo = gitHubRepository.findByUserIdAndGitHubRepoId(userId, githubRepoId)
                                              .orElseGet(Repository::new);

            String fullName = remote.get("full_name") instanceof String name ? name : null;

            if (fullName == null || !fullName.contains("/")) {
                throw new RuntimeException("Invalid GitHub repository name");
            }

            String[] parts = fullName.split("/", 2);

            repo.setUserId(userId);
            repo.setGitHubRepoId(githubRepoId);

            repo.setOwner(parts[0]);
            repo.setName(parts[1]);
            repo.setFullName(fullName);

            repo.setPrivate(Boolean.TRUE.equals(remote.get("private")));

            repo.setDefaultBranch(
                    remote.get("default_branch") != null ? String.valueOf(remote.get("default_branch")) : "main");

            repo.setLanguage(
                    remote.get("language") != null ? String.valueOf(remote.get("language")) : null);

            repo.setHtmlUrl(
                    remote.get("html_url") != null ? String.valueOf(remote.get("html_url")) : null);

            repo.setDescription(
                    remote.get("description") != null ? String.valueOf(remote.get("description")) : null);

            repo.setUpdatedAt(Instant.now());

            saved.add(gitHubRepository.save(repo));
        }
        List<Repository> storedRepos = gitHubRepository.findByUserId(userId);

        List<Repository> staleRepos = storedRepos.stream()
                                                 .filter(repo -> !remoteRepoIds.contains(repo.getGitHubRepoId()))
                                                 .toList();
        if (!staleRepos.isEmpty()) {
            gitHubRepository.deleteAll(staleRepos);
        }
        return saved.stream()
                    .sorted((a, b) -> a.getFullName().compareToIgnoreCase(b.getFullName()))
                    .map(this::toResponse)
                    .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<RepositoryDTO> listStored(UUID userId) {

        return gitHubRepository.findByUserIdOrderByFullNameAsc(userId)
                               .stream()
                               .map(this::toResponse)
                               .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public RepositoryDTO findById(UUID repoId, UUID userId) {

        return this.toResponse(this.requireOwned(repoId, userId));
    }

    @Override
    @Transactional(readOnly = true)
    public Repository requireOwned(UUID repoId, UUID userId) {

        return this.gitHubRepository.findByIdAndUserId(repoId, userId)
                                    .orElseThrow(() -> new NotFoundException(
                                            "Repository not found with id: " + repoId));
    }

    @Override
    public RepositoryDTO toResponse(Repository repo) {

        return new RepositoryDTO(repo.getId(), repo.getGitHubRepoId(), repo.getOwner(), repo.getName(),
                                 repo.getFullName(), repo.isPrivate(), repo.getDefaultBranch(), repo.getLanguage(),
                                 repo.getHtmlUrl(), repo.getDescription(), repo.getIndexStatus(), repo.getIndexedAt(),
                                 repo.getChunkCount(), repo.getFilesTotal(), repo.getFilesProcessed(),
                                 repo.getErrorMessage());
    }
}
