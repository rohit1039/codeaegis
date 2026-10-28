package com.codeaegis.backend.controller;

import com.codeaegis.backend.dto.RepositoryDTO;
import com.codeaegis.backend.entity.Repository;
import com.codeaegis.backend.entity.User;
import com.codeaegis.backend.service.github.GitHubRepositoryService;
import com.codeaegis.backend.service.index.IndexService;
import com.codeaegis.backend.service.user.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

import static java.util.Objects.isNull;

@RestController
@RequestMapping("/api/repos")
@RequiredArgsConstructor
public class RepositoryController {

    private final GitHubRepositoryService gitHubRepoService;
    private final UserService userService;
    private final IndexService indexService;

    @GetMapping
    public ResponseEntity<List<RepositoryDTO>> listRepositories(@RequestParam(name = "refresh") boolean refresh,
                                                                @AuthenticationPrincipal OAuth2User oAuth2User) {
        User user = this.userService.getCurrentLoggedInUser(oAuth2User);

        if (isNull(user)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }

        if (refresh) {
            return new ResponseEntity<>(gitHubRepoService.syncAndListRepos(user.getUid()), HttpStatus.OK);
        }
        return new ResponseEntity<>(gitHubRepoService.listStored(user.getUid()), HttpStatus.OK);
    }

    @GetMapping("/{id}")
    public ResponseEntity<RepositoryDTO> getRepository(@PathVariable UUID id,
                                                       @AuthenticationPrincipal OAuth2User oAuth2User) {
        User user = this.userService.getCurrentLoggedInUser(oAuth2User);

        if (isNull(user)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        return new ResponseEntity<>(gitHubRepoService.findById(id, user.getUid()), HttpStatus.OK);
    }

    @PostMapping("/{id}/index")
    public ResponseEntity<RepositoryDTO> indexRepository(@PathVariable UUID id,
                                                         @AuthenticationPrincipal OAuth2User oAuth2User) {
        User user = this.userService.getCurrentLoggedInUser(oAuth2User);

        if (isNull(user)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        Repository repo = indexService.startIndexing(id, user.getUid());

        indexService.indexAsync(id, user.getUid());

        return ResponseEntity.status(HttpStatus.ACCEPTED).body(gitHubRepoService.toResponse(repo));
    }
}
