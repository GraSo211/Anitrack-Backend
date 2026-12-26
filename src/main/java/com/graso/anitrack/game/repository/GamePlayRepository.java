package com.graso.anitrack.game.repository;

import com.graso.anitrack.game.model.GamePlay;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface GamePlayRepository extends JpaRepository<GamePlay, UUID> {
    Optional<GamePlay> findByPlayerIdAndChallengeId(UUID playerId, UUID challengeId);

    List<GamePlay> findByPlayerIdAndChallengeDay(UUID playerId, LocalDate day);

    List<GamePlay> findByFinishedFalseAndChallengeDayBefore(LocalDate day);

    boolean existsByChallengeId(UUID challengeId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from GamePlay p where p.id = :id")
    Optional<GamePlay> findLocked(UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from GamePlay p where p.challenge.id = :challengeId")
    List<GamePlay> findLockedByChallenge(UUID challengeId);
}
