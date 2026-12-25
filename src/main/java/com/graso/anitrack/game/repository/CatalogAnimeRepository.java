package com.graso.anitrack.game.repository;

import com.graso.anitrack.game.model.CatalogAnime;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CatalogAnimeRepository extends JpaRepository<CatalogAnime, Integer> {
    List<CatalogAnime> findAllByOrderByPopularityRankAsc();
}
