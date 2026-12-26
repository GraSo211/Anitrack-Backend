package com.graso.anitrack.recommendation.service;

import com.graso.anitrack.anime.model.AnimeCard;
import com.graso.anitrack.animelist.model.AnimeItem;
import com.graso.anitrack.animelist.model.Status;
import com.graso.anitrack.recommendation.model.Recommendation;
import com.graso.anitrack.recommendation.model.RecommendedAnime;
import com.graso.anitrack.recommendation.model.Seed;
import com.graso.anitrack.recommendation.model.SeedMedia;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

class RecommendationRankerTest {

    private static final Seed A = new Seed(1, "A", 0.9);
    private static final Seed B = new Seed(2, "B", 0.8);
    private static final Seed C = new Seed(3, "C", 0.7);

    @Test
    void seedsNeedScoreSevenAndNotDroppedOrPlanned() {
        var seeds = RecommendationRanker.selectSeeds(List.of(
                item(1, 6, Status.COMPLETED), item(2, 7, Status.WATCHING), item(3, 9, Status.DROPPED),
                item(4, 9, Status.PLAN_TO_WATCH), item(5, 10, null), item(6, 7, Status.ON_HOLD),
                item(7, null, Status.COMPLETED)));

        assertThat(seeds).extracting(Seed::malId).containsExactly(5, 2, 6);
        assertThat(seeds).extracting(Seed::weight).containsExactly(1.0, 0.7, 0.7);
    }

    @Test
    void fallsBackToUnscoredCompletedOnly() {
        var seeds = RecommendationRanker.selectSeeds(List.of(
                item(3, 0, Status.COMPLETED), item(1, null, Status.COMPLETED),
                item(2, 4, Status.COMPLETED), item(4, null, Status.WATCHING), item(5, 0, null)));

        assertThat(seeds).extracting(Seed::malId).containsExactly(1, 3);
        assertThat(seeds).extracting(Seed::weight).containsOnly(0.7);
    }

    @Test
    void seedsAreCappedAt25ByScoreThenId() {
        var list = new java.util.ArrayList<>(IntStream.rangeClosed(1, 30)
                .mapToObj(id -> item(31 - id, 8, Status.COMPLETED)).toList());
        list.add(item(99, 9, Status.COMPLETED));

        var seeds = RecommendationRanker.selectSeeds(list);

        assertThat(seeds).hasSize(25);
        assertThat(seeds).extracting(Seed::malId).startsWith(99, 1, 2).endsWith(24);
    }

    @Test
    void excludesListedAndSeedMalIdsButKeepsNullMalId() {
        var media = media(1, List.of(),
                rec(10, card(100, 50)), rec(10, card(101, 2)), rec(10, card(102, null)), rec(10, card(103, 60)));

        var result = RecommendationRanker.rank(List.of(A, B), List.of(media), Set.of(50), Set.of(), 10);

        assertThat(result).extracting(r -> r.anime().id()).containsExactly(102, 103);
    }

    @Test
    void sumsContributionsAndReportsTopTwoTitles() {
        var shared = card(100, 100);
        var result = RecommendationRanker.rank(List.of(A, B, C), List.of(
                        media(1, List.of(), rec(5, shared), rec(100, card(200, 200))),
                        media(2, List.of(), rec(50, shared)),
                        media(3, List.of(), rec(100, shared))),
                Set.of(), Set.of(), 10);

        assertThat(result).extracting(r -> r.anime().id()).containsExactly(100, 200);
        assertThat(result.get(0).becauseOf()).containsExactly("C", "B");
        assertThat(result.get(1).becauseOf()).containsExactly("A");
    }

    @Test
    void tiesBreakByAverageScoreNullsLastThenIdAndCantLimits() {
        var media = media(1, List.of(),
                rec(10, card(1, 11, null)), rec(10, card(4, 14, 70)), rec(10, card(3, 13, 70)),
                rec(10, card(2, 12, 90)));

        assertThat(RecommendationRanker.rank(List.of(A), List.of(media), Set.of(), Set.of(), 10))
                .extracting(r -> r.anime().id()).containsExactly(2, 3, 4, 1);
        assertThat(RecommendationRanker.rank(List.of(A), List.of(media), Set.of(), Set.of(), 2))
                .extracting(r -> r.anime().id()).containsExactly(2, 3);
    }

    @Test
    void genreAffinityBoostsMatchingCandidates() {
        var media = media(1, List.of("Drama"),
                rec(10, card(1, 11, 90, "Comedy")),
                rec(10, card(2, 12, 50, "Drama")),
                rec(10, card(3, 13, 60, "Drama", "Comedy")),
                // 20 votos sin géneros afines quedan por debajo de 10 votos con afinidad total
                rec(20, card(4, 14, 10)),
                rec(40, card(5, 15, 10)));

        assertThat(RecommendationRanker.rank(List.of(A), List.of(media), Set.of(), Set.of(), 10))
                .extracting(r -> r.anime().id()).containsExactly(5, 2, 4, 3, 1);
    }

    @Test
    void seedWeightDecidesTheOrder() {
        // 0.9 * ln(11) = 2.158 supera a 0.7 * ln(13) = 1.795 aunque tenga menos votos
        var result = RecommendationRanker.rank(List.of(A, C), List.of(
                        media(3, List.of(), rec(12, card(1, 11))),
                        media(1, List.of(), rec(10, card(2, 12)))),
                Set.of(), Set.of(), 10);

        assertThat(result).extracting(r -> r.anime().id()).containsExactly(2, 1);
    }

    private static AnimeItem item(int id, Integer score, Status status) {
        return new AnimeItem(id, "T" + id, null, status, score, 0, false, null);
    }

    private static SeedMedia media(int idMal, List<String> genres, RecommendedAnime... recs) {
        return new SeedMedia(idMal, genres, List.of(recs));
    }

    private static RecommendedAnime rec(int rating, AnimeCard card) {
        return new RecommendedAnime(rating, card, List.of());
    }

    private static AnimeCard card(int id, Integer idMal) {
        return card(id, idMal, null);
    }

    private static AnimeCard card(int id, Integer idMal, Integer averageScore, String... genres) {
        return new AnimeCard(id, idMal, null, null, "TV", averageScore, List.of(genres), null, null);
    }
}
