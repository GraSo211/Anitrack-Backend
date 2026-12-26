package com.graso.anitrack.game.repository;

import com.graso.anitrack.game.model.GamePlayer;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface GamePlayerRepository extends JpaRepository<GamePlayer, UUID> {
    Optional<GamePlayer> findByMalUserId(Integer malUserId);

    Optional<GamePlayer> findByGuestId(UUID guestId);
}
