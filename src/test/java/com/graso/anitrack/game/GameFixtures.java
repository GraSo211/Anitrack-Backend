package com.graso.anitrack.game;

import com.graso.anitrack.game.model.CatalogAnime;

import java.util.List;

public final class GameFixtures {

    private GameFixtures() {
    }

    public static CatalogAnime.CatalogAnimeBuilder anime(int id, int rank) {
        return CatalogAnime.builder()
                .anilistId(id).malId(id).romaji("Anime " + id).english("English " + id)
                .synonyms(List.of()).genres(List.of("Action", "Drama")).tags(List.of("Tag1", "Tag2", "Tag3", "Tag4"))
                .year(2013).episodes(25).score(84).season("SPRING").format("TV").source("MANGA").studio("WIT")
                .popularityRank(rank).franchiseId(id).sequel(false);
    }
}
