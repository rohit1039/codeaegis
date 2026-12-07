package com.codeaegis.backend.service.rag;

import com.codeaegis.backend.util.mapper.CitationMapper;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.FilterExpressionBuilder;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class RepositoryContextRetriever {

    private static final String NO_MATCHES = "(no matching code chunks found)";

    private final VectorStore vectorStore;
    private final CitationMapper citationMapper;

    public RetrievedContext retrieve(UUID repositoryId, String question) {

        var filter = new FilterExpressionBuilder()
                .eq(RAGSettings.METADATA_REPO_ID, repositoryId.toString())
                .build();

        var search = SearchRequest.builder()
                                  .query(question)
                                  .topK(RAGSettings.TOP_K_CHUNKS)
                                  .filterExpression(filter)
                                  .build();

        var documents = vectorStore.similaritySearch(search);

        var citations = documents.stream()
                                 .map(citationMapper::fromDocument)
                                 .distinct()
                                 .toList();

        var contextText = documents.stream()
                                   .map(Document::getText)
                                   .collect(Collectors.joining("\n\n---\n\n"));

        if (contextText.isBlank()) {
            contextText = NO_MATCHES;
        }
        return new RetrievedContext(citations, contextText);
    }
}
