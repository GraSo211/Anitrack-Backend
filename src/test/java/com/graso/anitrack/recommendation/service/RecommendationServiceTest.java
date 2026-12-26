package com.graso.anitrack.recommendation.service;

import com.graso.anitrack.anime.client.anilist.AniListClient;
import com.graso.anitrack.anime.model.AnimeCard;
import com.graso.anitrack.animelist.model.AnimeItem;
import com.graso.anitrack.animelist.model.AnimeList;
import com.graso.anitrack.animelist.model.Status;
import com.graso.anitrack.animelist.service.AnimeListService;
import com.graso.anitrack.recommendation.model.RecommendedAnime;
import com.graso.anitrack.recommendation.model.SeedMedia;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class RecommendationServiceTest {

    private final AnimeListService animeListService = mock(AnimeListService.class);
    private final AniListClient aniListClient = mock(AniListClient.class);
    private final RecommendationService service = new RecommendationService(animeListService, aniListClient);

    @Test
    void withoutLikedAnimesReturnsEmptyAndSkipsAniList() {
        listIs(item(1, 3, Status.COMPLETED), item(2, null, Status.PLAN_TO_WATCH));

        var result = service.getRecommendations("token", 20);

        assertThat(result.basedOn()).isZero();
        assertThat(result.recommendations()).isEmpty();
        verifyNoInteractions(aniListClient);
    }

    @Test
    void excludesEveryListedAnimeByMalIdWhateverItsStatus() {
        listIs(item(1, 9, Status.COMPLETED), item(2, 2, Status.DROPPED), item(3, null, Status.PLAN_TO_WATCH));
        when(aniListClient.findRecommendationsByMalIds(List.of(1))).thenReturn(List.of(new SeedMedia(1, List.of(),
                List.of(rec(2, 500), rec(3, 501), rec(4, 2)))));

        var result = service.getRecommendations("token", 20);

        assertThat(result.basedOn()).isEqualTo(1);
        // el id de AniList 2 no es el MAL id 2: solo cuenta el MAL id
        assertThat(result.recommendations()).extracting(r -> r.anime().idMal()).containsExactly(4);
    }

    @Test
    void onlyCompletedPrequelsUnlockASequel() {
        listIs(item(1, 9, Status.COMPLETED), item(2, 9, Status.WATCHING), item(3, null, Status.PLAN_TO_WATCH));
        when(aniListClient.findRecommendationsByMalIds(List.of(1, 2))).thenReturn(List.of(new SeedMedia(1, List.of(),
                List.of(sequel(10, 1), sequel(11, 2), sequel(12, 3), sequel(13, 99)))));

        var result = service.getRecommendations("token", 20);

        assertThat(result.recommendations()).extracting(r -> r.anime().idMal()).containsExactly(10);
    }

    private static RecommendedAnime sequel(int idMal, int prequelMalId) {
        return new RecommendedAnime(10, rec(idMal, idMal).anime(), List.of(prequelMalId));
    }

    private void listIs(AnimeItem... items) {
        when(animeListService.getAnimeListUseCase("token", null)).thenReturn(new AnimeList(List.of(items)));
    }

    private static AnimeItem item(int id, Integer score, Status status) {
        return new AnimeItem(id, "T" + id, null, status, score, 0, false, null);
    }

    private static RecommendedAnime rec(int idMal, int aniListId) {
        return new RecommendedAnime(10,
                new AnimeCard(aniListId, idMal, null, null, "TV", 80, List.of(), null, null),
                List.of());
    }
}
