package com.codeaegis.backend.service.repository;

import com.codeaegis.backend.service.rag.RAGSettings;
import com.codeaegis.backend.util.filter.RepositoryFileFilter;
import org.springframework.ai.document.Document;
import org.springframework.ai.transformer.splitter.TokenTextSplitter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

@Component
public class RepositoryChunker {

    private final TokenTextSplitter splitter;
    private final RepositoryFileFilter repositoryFileFilter;

    public RepositoryChunker(@Value("${app.indexing.chunk-size:800}") int chunkSize,
                             RepositoryFileFilter repositoryFileFilter) {

        // Spring AI splits by tokens; ~4 characters per token is a reasonable default for code.
        int chunkTokens = Math.max(50, chunkSize / 4);

        this.splitter = TokenTextSplitter.builder().withChunkSize(chunkTokens).build();
        this.repositoryFileFilter = repositoryFileFilter;
    }

    private static Map<String, Object> baseMetadata(String repoId, String filePath, String language) {
        Map<String, Object> metadata = new HashMap<>();
        metadata.put(RAGSettings.METADATA_REPO_ID, repoId);
        metadata.put("filePath", filePath);
        metadata.put("language", language);
        return metadata;
    }

    private static Document withChunkIndex(Document chunk,
                                           String repoId,
                                           String filePath,
                                           String language,
                                           int chunkIndex) {
        Map<String, Object> metadata = new HashMap<>(chunk.getMetadata());
        metadata.put(RAGSettings.METADATA_REPO_ID, repoId);
        metadata.put("filePath", filePath);
        metadata.put("language", language);
        metadata.put("chunkIndex", chunkIndex);
        return new Document(chunk.getText(), metadata);
    }

    public List<Document> chunkFile(String repoId, String filePath, String content) {
        if (content == null || content.isBlank()) {
            return Collections.emptyList();
        }

        String language = repositoryFileFilter.detectLanguage(filePath);
        String header = "// File: " + filePath + "\n";

        Document source = new Document(header + content, baseMetadata(repoId, filePath, language));
        List<Document> split = splitter.apply(List.of(source));

        return IntStream.range(0, split.size())
                        .mapToObj(i -> withChunkIndex(split.get(i), repoId, filePath, language, i))
                        .toList();
    }
}
