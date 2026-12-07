package com.codeaegis.backend.repository;

import com.codeaegis.backend.entity.User;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UserRepository extends JpaRepository<User, UUID> {

    Optional<User> findByGitHubId(Long githubId);
}
