package com.graso.anitrack.anime.client.anilist;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class AniListClientQueriesTest {

    @Test
    void detailQueryAsksForAllNewFields() {
        assertThat(AniListClient.FETCH_ANIME_BY_ID_QUERY)
                .contains("rankings", "isMediaSpoiler", "externalLinks",
                        "characters(page: 1, perPage: 6, sort: [ROLE, RELEVANCE, ID])",
                        "voiceActors(language: JAPANESE", "staff(page: 1, perPage: 12, sort: [RELEVANCE, ID])");
    }

    @Test
    void batchQueryStaysLean() {
        assertThat(AniListClient.FETCH_ANIMES_BY_MAL_IDS_QUERY)
                .doesNotContain("rankings", "externalLinks", "characters", "staff");
    }
}
