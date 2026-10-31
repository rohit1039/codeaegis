package com.codeaegis.backend.dto.chat.response;

import com.codeaegis.backend.dto.CitationDTO;
import com.codeaegis.backend.entity.ChatRole;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record ChatMessageResponse(UUID id, ChatRole role, String content, List<CitationDTO> citations,
                                  Instant createdAt) {
}
