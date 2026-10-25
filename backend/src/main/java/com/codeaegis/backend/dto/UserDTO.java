package com.codeaegis.backend.dto;

import java.util.UUID;

public record UserDTO(UUID uid, Long gitHubId, String gitHubUsername, String displayName, String avatarUrl,
                      Integer followers, Integer following) {
}