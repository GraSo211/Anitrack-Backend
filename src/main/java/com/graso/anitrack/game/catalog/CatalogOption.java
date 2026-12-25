package com.graso.anitrack.game.catalog;

import com.graso.anitrack.game.model.CatalogAnime;

public record CatalogOption(int id, String title, String english, Integer year) {
    public static CatalogOption from(CatalogAnime anime) {
        return new CatalogOption(anime.getAnilistId(), anime.title(), anime.getEnglish(), anime.getYear());
    }
}
