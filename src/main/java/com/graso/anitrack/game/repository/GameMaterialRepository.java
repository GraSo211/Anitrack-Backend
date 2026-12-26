package com.graso.anitrack.game.repository;

import com.graso.anitrack.game.model.GameMaterial;
import com.graso.anitrack.game.model.GameType;
import com.graso.anitrack.game.model.MaterialStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public interface GameMaterialRepository extends JpaRepository<GameMaterial, UUID> {
    List<GameMaterial> findByGameTypeAndStatusNot(GameType gameType, MaterialStatus excluded);

    List<GameMaterial> findByGameTypeAndStatus(GameType gameType, MaterialStatus status);

    List<GameMaterial> findByGameType(GameType gameType);

    List<GameMaterial> findByLastUsedOn(LocalDate day);
}
