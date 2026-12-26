package com.graso.anitrack.anime.client.anilist;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

public interface AniListResponseRepository extends JpaRepository<AniListResponse, String> {

    @Transactional
    @Modifying
    @Query("delete from AniListResponse r where r.fetchedAt < :limit")
    int deleteOlderThan(Instant limit);
}
