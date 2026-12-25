package com.graso.anitrack.game.repository;

import com.graso.anitrack.game.model.GameAttempt;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface GameAttemptRepository extends JpaRepository<GameAttempt, UUID> {
    Optional<GameAttempt> findByPlayIdAndRequestId(UUID playId, UUID requestId);
}
