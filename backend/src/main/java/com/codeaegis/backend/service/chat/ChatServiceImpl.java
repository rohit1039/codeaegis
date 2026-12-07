package com.codeaegis.backend.service.chat;

import com.codeaegis.backend.dto.chat.request.ChatSessionRequest;
import com.codeaegis.backend.dto.chat.response.ChatMessageResponse;
import com.codeaegis.backend.dto.chat.response.ChatSessionResponse;
import com.codeaegis.backend.entity.ChatMessage;
import com.codeaegis.backend.entity.ChatRole;
import com.codeaegis.backend.entity.ChatSession;
import com.codeaegis.backend.entity.IndexStatus;
import com.codeaegis.backend.entity.Repository;
import com.codeaegis.backend.exception.BadRequestException;
import com.codeaegis.backend.exception.NotFoundException;
import com.codeaegis.backend.repository.ChatMessageRepository;
import com.codeaegis.backend.repository.ChatSessionRepository;
import com.codeaegis.backend.service.rag.RepositoryContextRetriever;
import com.codeaegis.backend.service.repository.RepositoryService;
import com.codeaegis.backend.util.mapper.CitationMapper;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@Slf4j
@Service
@RequiredArgsConstructor
public class ChatServiceImpl implements ChatService {

    private final ChatSessionRepository chatSessionRepository;
    private final ChatMessageRepository chatMessageRepository;
    private final RepositoryService repositoryService;
    private final RepositoryContextRetriever repositoryContextRetriever;
    private final ChatPromptBuilder chatPromptBuilder;
    private final ChatStreamHandler chatStreamHandler;
    private final CitationMapper citationMapper;

    @Transactional
    public ChatSessionResponse createSession(UUID userId, ChatSessionRequest request) {
        Repository repo = repositoryService.requireOwned(request.repositoryId(), userId);
        log.info(repo.getIndexStatus().name());
        if (repo.getIndexStatus() != IndexStatus.READY) {
            throw new BadRequestException("Repository must be indexed before chatting");
        }

        String title = request.title() != null && !request.title().isBlank()
                       ? request.title()
                       : "Chat with " + repo.getFullName();

        ChatSession session = ChatSession.builder()
                                         .userId(userId)
                                         .repositoryId(repo.getId())
                                         .title(title)
                                         .build();
        session = chatSessionRepository.save(session);
        return toSessionResponse(session);
    }

    @Transactional(readOnly = true)
    public List<ChatSessionResponse> listSessions(UUID userId, UUID repositoryId) {
        repositoryService.requireOwned(repositoryId, userId);
        return chatSessionRepository
                .findByUserIdAndRepositoryIdOrderByCreatedAtDesc(userId, repositoryId)
                .stream()
                .map(this::toSessionResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<ChatMessageResponse> getMessages(UUID userId, UUID sessionId) {
        ChatSession session = requireSession(userId, sessionId);
        return chatMessageRepository.findBySessionIdOrderByCreatedAtAsc(session.getId()).stream()
                                    .map(this::toMessageResponse)
                                    .toList();
    }

    @Transactional(readOnly = true)
    public ChatSession requireSession(UUID userId, UUID sessionId) {
        return chatSessionRepository.findByIdAndUserId(sessionId, userId)
                                    .orElseThrow(() -> new NotFoundException("Chat session not found"));
    }

    public SseEmitter streamReply(UUID userId, UUID sessionId, String userContent) {

        // 1. Ensure the session exists and the repo is indexed
        ChatSession session = requireSession(userId, sessionId);
        Repository repo = repositoryService.requireOwned(session.getRepositoryId(), userId);
        if (repo.getIndexStatus() != IndexStatus.READY) {
            throw new BadRequestException("Repository is not ready for chat");
        }

        // 2. Persist the user's message
        ChatMessage userMessage = chatMessageRepository.save(ChatMessage.builder()
                                                                        .sessionId(session.getId())
                                                                        .role(ChatRole.USER)
                                                                        .content(userContent)
                                                                        .build());

        // 3. RAG retrieval — find code chunks similar to the question
        var retrievedContext = repositoryContextRetriever.retrieve(repo.getId(), userContent);

        // 4. Build LLM prompts from retrieved context + question
        String systemPrompt = chatPromptBuilder.systemPrompt(repo.getFullName());
        String userPrompt = chatPromptBuilder.userPrompt(retrievedContext.contextText(), userContent);

        // 5. Stream OpenAI response to the client (SSE)
        return chatStreamHandler.stream(
                session.getId(),
                toMessageResponse(userMessage),
                retrievedContext.citations(),
                systemPrompt,
                userPrompt);
    }

    private ChatSessionResponse toSessionResponse(ChatSession session) {
        return new ChatSessionResponse(
                session.getId(),
                session.getRepositoryId(),
                session.getTitle(),
                session.getCreatedAt());
    }

    private ChatMessageResponse toMessageResponse(ChatMessage message) {
        return new ChatMessageResponse(
                message.getId(),
                message.getRole(),
                message.getContent(),
                citationMapper.fromJson(message.getCitations()),
                message.getCreatedAt());
    }
}