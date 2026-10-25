package com.codeaegis.backend.service.user;

import com.codeaegis.backend.entity.User;
import com.codeaegis.backend.exception.NotFoundException;
import com.codeaegis.backend.repository.UserRepository;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.encrypt.TextEncryptor;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.stereotype.Service;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class UserServiceImpl implements UserService {

    private final UserRepository userRepository;
    private final TextEncryptor tokenEncryptor;

    @Override
    public Optional<User> findUserByGitHubId(Long githubId) {
        return userRepository.findByGitHubId(githubId);
    }

    @Override
    @Transactional
    public User upsertFromGitHub(Map<String, Object> attributes, String accessToken, String scopes) {

        Long gitHubId = ((Number) attributes.get("id")).longValue();
        String login = attributes.get("login").toString();
        String name = attributes.get("name") != null ? attributes.get("name").toString() : login;
        Integer followers = (Integer) attributes.get("followers");
        Integer following = (Integer) attributes.get("following");
        String avatarUrl = attributes.get("avatar_url") != null ? attributes.get("avatar_url").toString() : login;

        String encryptedAccessToken = tokenEncryptor.encrypt(accessToken);

        User user = userRepository.findByGitHubId(gitHubId).orElseGet(User::new);
        user.setGitHubId(gitHubId);
        user.setGitHubUsername(login);
        user.setTokenScope(scopes);
        user.setAvatarUrl(avatarUrl);
        user.setFollowers(followers);
        user.setFollowing(following);
        user.setDisplayName(name);
        user.setAccessToken(encryptedAccessToken);

        return this.userRepository.save(user);
    }

    @Transactional
    public User findByUserId(UUID id) {
        return this.userRepository.findById(id)
                                  .orElseThrow(() -> new NotFoundException("User not found with id: " + id));
    }

    @Override
    public String decryptAccessToken(User user) {
        return tokenEncryptor.decrypt(user.getAccessToken());
    }

    public User getCurrentLoggedInUser(OAuth2User oAuth2User) {
        Number gitHubId = oAuth2User.getAttribute("id");

        if (gitHubId == null) {
            return null;
        }
        return this.findUserByGitHubId(gitHubId.longValue()).orElseThrow(() -> new NotFoundException("User not found"));
    }
}
