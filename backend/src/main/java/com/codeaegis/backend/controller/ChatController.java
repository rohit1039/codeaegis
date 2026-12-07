package com.codeaegis.backend.controller;

import com.codeaegis.backend.dto.chat.request.ChatMessageRequest;
import com.codeaegis.backend.dto.chat.request.ChatSessionRequest;
import com.codeaegis.backend.dto.chat.response.ChatMessageResponse;
import com.codeaegis.backend.dto.chat.response.ChatSessionResponse;
import com.codeaegis.backend.service.chat.ChatService;
import com.codeaegis.backend.service.user.UserService;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@Slf4j
@RestController
@RequestMapping("/api/chat")
@RequiredArgsConstructor
public class ChatController {

    private final ChatService chatService;
    private final UserService userService;

    @PostMapping("/sessions")
    public ResponseEntity<ChatSessionResponse> createSession(@Valid @RequestBody ChatSessionRequest request,
                                                             @AuthenticationPrincipal OAuth2User oAuth2User) {
        UUID userId = this.userService.getCurrentLoggedInUser(oAuth2User).getUid();
        return ResponseEntity.ok(chatService.createSession(userId, request));
    }

    @GetMapping("/sessions")
    public List<ChatSessionResponse> listSessions(@RequestParam UUID repositoryId,
                                                  @AuthenticationPrincipal OAuth2User oAuth2User) {
        UUID userId = this.userService.getCurrentLoggedInUser(oAuth2User).getUid();
        return chatService.listSessions(userId, repositoryId);
    }

    @GetMapping("/sessions/{id}")
    public List<ChatMessageResponse> getMessages(@PathVariable UUID id,
                                                 @AuthenticationPrincipal OAuth2User oAuth2User) {
        UUID userId = this.userService.getCurrentLoggedInUser(oAuth2User).getUid();
        return chatService.getMessages(userId, id);
    }

    @PostMapping(value = "/sessions/{id}/messages", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter sendMessage(@PathVariable UUID id, @Valid @RequestBody ChatMessageRequest request,
                                  @AuthenticationPrincipal OAuth2User oAuth2User) {
        UUID userId = this.userService.getCurrentLoggedInUser(oAuth2User).getUid();
        return chatService.streamReply(userId, id, request.content());
    }
}
