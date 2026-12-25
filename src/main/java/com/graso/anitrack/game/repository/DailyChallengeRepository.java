package com.graso.anitrack.game.repository;

import com.graso.anitrack.game.model.DailyChallenge;
import com.graso.anitrack.game.model.GameType;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface DailyChallengeRepository extends JpaRepository<DailyChallenge, UUID> {
    Optional<DailyChallenge> findByGameTypeAndDay(GameType gameType, LocalDate day);

    List<DailyChallenge> findByDay(LocalDate day);
}
