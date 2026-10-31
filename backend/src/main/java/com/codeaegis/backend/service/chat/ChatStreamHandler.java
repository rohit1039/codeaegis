package com.codeaegis.backend.service.chat;

import com.codeaegis.backend.dto.CitationDTO;
import com.codeaegis.backend.dto.chat.response.ChatMessageResponse;
import com.codeaegis.backend.entity.ChatMessage;
import com.codeaegis.backend.entity.ChatRole;
import com.codeaegis.backend.repository.ChatMessageRepository;
import com.codeaegis.backend.service.rag.RAGSettings;
import com.codeaegis.backend.util.mapper.CitationMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.List;
import java.util.UUID;

/**
 * Generation step: call OpenAI via Spring AI and stream tokens to the browser over SSE.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class ChatStreamHandler {

    private final ChatModel chatModel;
    private final ChatMessageRepository chatMessageRepository;
    private final CitationMapper citationMapper;

    public SseEmitter stream(UUID sessionId, ChatMessageResponse savedUserMessage, List<CitationDTO> citations,
                             String systemPrompt,
                             String userPrompt) {

        SseEmitter emitter = new SseEmitter(RAGSettings.STREAM_TIMEOUT_MS);
        StringBuilder fullReply = new StringBuilder();

        try {
            emitter.send(SseEmitter.event()
                                   .name("user_message")
                                   .data(savedUserMessage));

            ChatClient.builder(chatModel)
                      .build()
                      .prompt()
                      .system(systemPrompt)
                      .user(userPrompt)
                      .stream()
                      .content()
                      .doOnNext(token -> appendToken(emitter, fullReply, token))
                      .doOnError(err -> {
                          log.error("Chat stream error", err);
                          emitter.completeWithError(err);
                      })
                      .doOnComplete(() -> completeStream(
                              emitter, sessionId, fullReply, citations))
                      .subscribe();
        } catch (Exception ex) {
            emitter.completeWithError(ex);
        }

        return emitter;
    }

    private void appendToken(SseEmitter emitter, StringBuilder fullReply, String token) {
        fullReply.append(token);
        try {
            emitter.send(SseEmitter.event()
                                   .name("token")
                                   .data(token, MediaType.APPLICATION_JSON));
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }

    private void completeStream(
            SseEmitter emitter,
            UUID sessionId,
            StringBuilder fullReply,
            List<CitationDTO> citations) {
        try {
            ChatMessage assistant =
                    this.chatMessageRepository.save(ChatMessage.builder()
                                                               .sessionId(sessionId)
                                                               .role(ChatRole.ASSISTANT)
                                                               .content(fullReply.toString())
                                                               .citations(citationMapper.toJson(citations))
                                                               .build());
            emitter.send(SseEmitter.event()
                                   .name("assistant_message")
                                   .data(toMessageResponse(assistant)));
            emitter.send(SseEmitter.event().name("done").data("[DONE]"));
            emitter.complete();
        } catch (Exception ex) {
            emitter.completeWithError(ex);
        }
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
