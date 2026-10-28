package com.codeaegis.backend.service.github;

import com.codeaegis.backend.dto.RepositoryDTO;
import com.codeaegis.backend.entity.Repository;

import java.util.List;
import java.util.UUID;

public interface GitHubRepositoryService {

    List<RepositoryDTO> syncAndListRepos(UUID userId);

    List<RepositoryDTO> listStored(UUID userId);

    RepositoryDTO findById(UUID repoId, UUID userId);

    RepositoryDTO toResponse(Repository repo);
}
