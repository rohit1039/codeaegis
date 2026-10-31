package com.codeaegis.backend.service.chat;

import com.codeaegis.backend.dto.chat.request.ChatSessionRequest;
import com.codeaegis.backend.dto.chat.response.ChatMessageResponse;
import com.codeaegis.backend.dto.chat.response.ChatSessionResponse;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.List;
import java.util.UUID;

public interface ChatService {

    ChatSessionResponse createSession(UUID userId, ChatSessionRequest sessionRequest);

    List<ChatSessionResponse> listSessions(UUID userId, UUID repositoryId);

    List<ChatMessageResponse> getMessages(UUID userId, UUID sessionId);

    SseEmitter streamReply(UUID userId, UUID sessionId, String userContent);
}
