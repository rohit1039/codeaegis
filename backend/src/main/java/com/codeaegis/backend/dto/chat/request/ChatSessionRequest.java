package com.codeaegis.backend.dto.chat.request;

import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record ChatSessionRequest(@NotNull UUID repositoryId, String title) {
}
