package com.codeaegis.backend.dto.chat.request;

import jakarta.validation.constraints.NotBlank;

public record ChatMessageRequest(@NotBlank String content) {
}
