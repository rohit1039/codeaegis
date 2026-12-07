package com.codeaegis.backend.controller;

import com.codeaegis.backend.dto.RepositoryDTO;
import com.codeaegis.backend.dto.security.request.SecurityScanRequest;
import com.codeaegis.backend.dto.security.response.SecurityScanResponse;
import com.codeaegis.backend.entity.Repository;
import com.codeaegis.backend.entity.User;
import com.codeaegis.backend.service.index.IndexService;
import com.codeaegis.backend.service.repository.RepositoryService;
import com.codeaegis.backend.service.repository.scan.SecurityScanService;
import com.codeaegis.backend.service.user.UserService;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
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

import static java.util.Objects.isNull;

@RestController
@RequestMapping("/api/repos")
@RequiredArgsConstructor
public class RepositoryController {

    private final RepositoryService repositoryService;
    private final SecurityScanService securityScanService;
    private final UserService userService;
    private final IndexService indexService;

    @GetMapping
    public ResponseEntity<List<RepositoryDTO>> listRepositories(
            @RequestParam(name = "refresh") boolean refresh, @AuthenticationPrincipal OAuth2User oAuth2User) {
        User user = this.userService.getCurrentLoggedInUser(oAuth2User);

        if (isNull(user)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }

        if (refresh) {
            return new ResponseEntity<>(repositoryService.syncAndListRepos(user.getUid()), HttpStatus.OK);
        }
        return new ResponseEntity<>(repositoryService.listStored(user.getUid()), HttpStatus.OK);
    }

    @GetMapping("/{id}")
    public ResponseEntity<RepositoryDTO> getRepository(
            @PathVariable UUID id, @AuthenticationPrincipal OAuth2User oAuth2User) {
        User user = this.userService.getCurrentLoggedInUser(oAuth2User);

        if (isNull(user)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        return new ResponseEntity<>(repositoryService.findById(id, user.getUid()), HttpStatus.OK);
    }

    @PostMapping("/{id}/index")
    public ResponseEntity<RepositoryDTO> indexRepository(
            @PathVariable UUID id, @AuthenticationPrincipal OAuth2User oAuth2User) {
        User user = this.userService.getCurrentLoggedInUser(oAuth2User);

        if (isNull(user)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        Repository repo = indexService.startIndexing(id, user.getUid());

        indexService.indexAsync(id, user.getUid());

        return ResponseEntity.status(HttpStatus.ACCEPTED).body(repositoryService.toResponse(repo));
    }

    @PostMapping("/{id}/scan")
    public ResponseEntity<SecurityScanResponse> scanRepository(
            @PathVariable UUID id,
            @RequestBody(required = false) SecurityScanRequest securityScanRequest,
            @AuthenticationPrincipal OAuth2User oAuth2User) {

        User user = userService.getCurrentLoggedInUser(oAuth2User);

        if (user == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        SecurityScanResponse response = securityScanService.startScanning(id, user.getUid(), securityScanRequest);

        this.securityScanService.scanAsync(response.id(), securityScanRequest.severityLevel());

        return ResponseEntity.status(HttpStatus.ACCEPTED).body(response);
    }

    @GetMapping("/{id}/scans/{scanId}")
    public ResponseEntity<SecurityScanResponse> getSecurityScan(
            @PathVariable UUID repoId, @PathVariable UUID scanId, @AuthenticationPrincipal OAuth2User oAuth2User) {

        User user = userService.getCurrentLoggedInUser(oAuth2User);

        if (isNull(user)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        SecurityScanResponse response = securityScanService.getScanResponse(repoId, scanId, user.getUid());

        return ResponseEntity.ok(response);
    }

    @GetMapping("/all/scans")
    public ResponseEntity<List<SecurityScanResponse>> getAllSecurityScans(@AuthenticationPrincipal OAuth2User oAuth2User) {

        User user = userService.getCurrentLoggedInUser(oAuth2User);

        if (isNull(user)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        List<SecurityScanResponse> response = securityScanService.getCompleteScanReport();

        return ResponseEntity.ok(response);
    }
}
