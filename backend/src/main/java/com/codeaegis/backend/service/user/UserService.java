package com.codeaegis.backend.service.user;

import com.codeaegis.backend.entity.User;
import org.springframework.security.oauth2.core.user.OAuth2User;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public interface UserService {

    User findByUserId(UUID id);

    Optional<User> findUserByGitHubId(Long githubId);

    User upsertFromGitHub(Map<String, Object> attributes, String accessToken, String scopes);

    String decryptAccessToken(User user);

    User getCurrentLoggedInUser(OAuth2User oAuth2User);
}
