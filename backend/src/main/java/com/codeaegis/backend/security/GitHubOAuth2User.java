package com.codeaegis.backend.security;

import com.codeaegis.backend.entity.User;
import lombok.AllArgsConstructor;
import lombok.Getter;
import org.jspecify.annotations.NonNull;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.oauth2.core.user.OAuth2User;

import java.util.Collection;
import java.util.Map;
import java.util.UUID;

@AllArgsConstructor
@Getter
public class GitHubOAuth2User implements OAuth2User {

    private final User user;
    private final Map<String, Object> attributes;

    @Override
    public @NonNull Map<String, Object> getAttributes() {
        return attributes;
    }

    public UUID getId() {
        return user.getUid();
    }

    @Override
    public @NonNull Collection<? extends GrantedAuthority> getAuthorities() {
        return AuthorityUtils.createAuthorityList("ROLE_USER");
    }

    @Override
    public @NonNull String getName() {
        return user.getGitHubId().toString();
    }
}