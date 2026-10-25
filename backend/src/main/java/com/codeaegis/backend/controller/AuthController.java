package com.codeaegis.backend.controller;

import com.codeaegis.backend.dto.UserDTO;
import com.codeaegis.backend.entity.User;
import com.codeaegis.backend.service.user.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Optional;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/auth")
public class AuthController {

    private final UserService userService;

    @Value("${codeaegis.github.login-url}")
    private String gitHubLoginUrl;

    @GetMapping("/login")
    public ResponseEntity<String> login() {
        return ResponseEntity.ok(gitHubLoginUrl);
    }

    @GetMapping("/user")
    public ResponseEntity<UserDTO> currentLoggedInUser(@AuthenticationPrincipal OAuth2User principal) {

        if (principal == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }

        Number githubId = principal.getAttribute("id");

        if (githubId == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }

        Optional<User> userInDB = userService.findUserByGitHubId(githubId.longValue());

        if (userInDB.isEmpty()) {
            return ResponseEntity.notFound().build();
        }

        User user = userInDB.get();

        UserDTO userDTO = new UserDTO(user.getUid(), user.getGitHubId(), user.getGitHubUsername(),
                                      user.getDisplayName(), user.getAvatarUrl(), user.getFollowers(),
                                      user.getFollowing());

        return ResponseEntity.ok(userDTO);
    }
}
