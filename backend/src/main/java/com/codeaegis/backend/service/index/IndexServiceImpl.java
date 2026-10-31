package com.codeaegis.backend.service.index;

import com.codeaegis.backend.entity.IndexStatus;
import com.codeaegis.backend.entity.Repository;
import com.codeaegis.backend.exception.BadRequestException;
import com.codeaegis.backend.exception.NotFoundException;
import com.codeaegis.backend.repository.GitHubRepository;
import com.codeaegis.backend.service.github.GitHubClient;
import com.codeaegis.backend.service.rag.RAGSettings;
import com.codeaegis.backend.service.repository.RepositoryChunker;
import com.codeaegis.backend.service.user.UserService;
import com.codeaegis.backend.util.filter.RepositoryFileFilter;
import com.codeaegis.backend.util.github.GitHubRateLimiter;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.FilterExpressionBuilder;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class IndexServiceImpl implements IndexService {

    private static final int VECTOR_BATCH_SIZE = 32;
    private static final int PROGRESS_EVERY_N_FILES = 5;

    private final GitHubRepository gitHubRepository;
    private final UserService userService;
    private final GitHubClient gitHubClient;
    private final RepositoryFileFilter repositoryFileFilter;
    private final RepositoryChunker repoChunker;
    private final GitHubRateLimiter rateLimiter;
    private final VectorStore vectorStore;

    @Value("${app.indexing.max-file-bytes:102400}")
    private long maxFileBytes;

    @Override
    public Repository startIndexing(UUID repoId, UUID userId) {
        Repository repo = this.gitHubRepository.findByIdAndUserId(repoId, userId)
                                               .orElseThrow(() -> new NotFoundException("Repository not found"));

        if (repo.getIndexStatus() == IndexStatus.INDEXING) {
            throw new BadRequestException("Repository is already being indexed");
        }

        repo.setIndexStatus(IndexStatus.INDEXING);
        repo.setFilesProcessed(0);
        repo.setFilesTotal(0);
        repo.setChunkCount(0);
        repo.setErrorMessage(null);
        repo.setUpdatedAt(Instant.now());
        return this.gitHubRepository.save(repo);
    }

    @Override
    @Async("indexExecutor")
    public void indexAsync(UUID repoId, UUID userId) {
        try {
            doIndex(repoId, userId);
        } catch (Exception ex) {
            log.error("Indexing failed", ex);
            markFailed(repoId, ex.getMessage());
        }
    }

    private void doIndex(UUID repoId, UUID userId) {

        Repository repo = gitHubRepository.findById(repoId)
                                          .orElseThrow(() -> new NotFoundException("Repository not found"));
        String token = userService.decryptAccessToken(userService.findByUserId(userId));

        deleteExistingVectors(repoId.toString());

        Map<String, Object> tree = gitHubClient.getRepoTree(
                token, repo.getOwner(), repo.getName(), repo.getDefaultBranch());
        List<String> filePaths = listIndexableFiles(tree);

        updateProgress(repoId, filePaths.size(), 0, 0, IndexStatus.INDEXING, null);

        List<Document> batch = new ArrayList<>();
        int processed = 0;
        int totalChunks = 0;

        for (String path : filePaths) {
            try {
                String content = gitHubClient.getFileContent(
                        token, repo.getOwner(), repo.getName(), path);
                List<Document> chunks = repoChunker.chunkFile(repoId.toString(), path, content);
                batch.addAll(chunks);
                totalChunks += chunks.size();
                if (batch.size() >= VECTOR_BATCH_SIZE) {
                    vectorStore.add(batch);
                    batch.clear();
                }
            } catch (Exception ex) {
                log.warn("Skipping file {} in {}: {}", path, repo.getFullName(), ex.getMessage());
            }
            processed++;
            if (processed % PROGRESS_EVERY_N_FILES == 0 || processed == filePaths.size()) {
                updateProgress(repoId, filePaths.size(), processed, totalChunks, IndexStatus.INDEXING, null);
            }
            rateLimiter.pause();
        }

        if (!batch.isEmpty()) {
            vectorStore.add(batch);
        }
        markReady(repoId, filePaths.size(), processed, totalChunks, repo.getFullName());
    }


    @SuppressWarnings("unchecked")
    private List<String> listIndexableFiles(Map<String, Object> tree) {
        if (tree == null || tree.get("tree") == null) {
            return List.of();
        }

        List<Map<String, Object>> entries = (List<Map<String, Object>>) tree.get("tree");
        return entries.stream()
                      .filter(entry -> "blob".equals(String.valueOf(entry.get("type"))))
                      .filter(entry -> {
                          String path = String.valueOf(entry.get("path"));
                          long size = entry.get("size") instanceof Number n ? n.longValue() : 0L;
                          return repositoryFileFilter.isEligible(path, size, maxFileBytes);
                      })
                      .map(entry -> String.valueOf(entry.get("path")))
                      .toList();
    }

    private void deleteExistingVectors(String repoId) {
        try {
            var filter = new FilterExpressionBuilder().eq(RAGSettings.METADATA_REPO_ID, repoId).build();
            vectorStore.delete(filter);
        } catch (Exception ex) {
            log.warn("Could not delete existing vectors for repo {}: {}", repoId, ex.getMessage());
        }
    }

    @Transactional
    public void updateProgress(UUID repoId, int total, int processed, int chunks, IndexStatus status, String error) {

        gitHubRepository.findById(repoId).ifPresent(repo -> {
            repo.setFilesTotal(total);
            repo.setFilesProcessed(processed);
            repo.setChunkCount(chunks);
            repo.setIndexStatus(status);
            repo.setErrorMessage(error);
            repo.setUpdatedAt(Instant.now());
            gitHubRepository.save(repo);
        });
    }

    @Transactional
    public void markReady(UUID repoId, int totalFiles, int processedFiles, int totalChunks, String fullName) {
        gitHubRepository.findById(repoId).ifPresent(repo -> {
            repo.setIndexStatus(IndexStatus.READY);
            repo.setFilesTotal(totalFiles);
            repo.setFilesProcessed(processedFiles);
            repo.setChunkCount(totalChunks);
            repo.setIndexedAt(Instant.now());
            repo.setErrorMessage(null);
            repo.setUpdatedAt(Instant.now());
            gitHubRepository.save(repo);
        });
        log.info("Indexed {} files ({} chunks) for {}", processedFiles, totalChunks, fullName);
    }

    @Transactional
    public void markFailed(UUID repoId, String message) {
        gitHubRepository.findById(repoId).ifPresent(repo -> {
            repo.setIndexStatus(IndexStatus.FAILED);
            repo.setErrorMessage(message != null && message.length() > 2000
                                         ? message.substring(0, 2000)
                                         : message);
            repo.setUpdatedAt(Instant.now());
            gitHubRepository.save(repo);
        });
    }

}
