package com.graso.anitrack.game.repository;

import com.graso.anitrack.game.model.MediaAsset;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface MediaAssetRepository extends JpaRepository<MediaAsset, UUID> {
    Optional<MediaAsset> findFirstBySourceUrlAndClipSeconds(String sourceUrl, Integer clipSeconds);
}
