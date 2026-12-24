package com.graso.anitrack.recommendation.service;

import com.graso.anitrack.anime.client.anilist.dto.ResponseRecommendationsAniListDto.Data;
import com.graso.anitrack.anime.client.anilist.mapper.AniListAnimeMapper;
import com.graso.anitrack.recommendation.model.PartialDate;
import com.graso.anitrack.recommendation.model.Recommendation;
import com.graso.anitrack.recommendation.model.Seed;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/** Secuelas: del DTO de AniList al ranking, con casos reales. */
class RecommendationPrequelTest {

    private static final Seed SEED = new Seed(1, "Seed", 0.9);

    @Test
    void laterPrequelMovieDoesNotCount() {
        // Jujutsu Kaisen: la película 0 (MAL 48561) se estrenó después de la serie
        var jjk = candidate(40748, date(2020, 10, 3), prequel(48561, "MOVIE", date(2021, 12, 24)));

        assertThat(recommended(Set.of(), jjk)).containsExactly(40748);
    }

    @Test
    void earlierTvPrequelMustBeCompleted() {
        // Shingeki no Kyojin Season 3 Part 2
        var snk = candidate(38524, date(2019, 4, 29), prequel(35760, "TV", date(2018, 7, 23)));

        assertThat(recommended(Set.of(), snk)).isEmpty();
        assertThat(recommended(Set.of(35760), snk)).containsExactly(38524);
    }

    @Test
    void ovaAndMusicPrequelsDoNotCount() {
        // Steins;Gate 0
        var steinsGate0 = candidate(30484, date(2018, 4, 12), prequel(32188, "OVA", date(2015, 12, 3)));
        var music = candidate(900, date(2018, 4, 12), prequel(901, "MUSIC", date(2015, 1, 1)));

        assertThat(recommended(Set.of(), steinsGate0, music)).containsExactlyInAnyOrder(30484, 900);
    }

    @Test
    void oneCompletedPrequelIsEnough() {
        // Kimetsu no Yaiba: Yuukaku-hen, con la precuela en serie y en película
        var yuukaku = candidate(47778, date(2021, 12, 5),
                prequel(49926, "TV", date(2021, 10, 10)), prequel(40456, "MOVIE", date(2020, 10, 16)));

        assertThat(recommended(Set.of(), yuukaku)).isEmpty();
        assertThat(recommended(Set.of(40456), yuukaku)).containsExactly(47778);
        assertThat(recommended(Set.of(49926), yuukaku)).containsExactly(47778);
    }

    @Test
    void specialSequelOfSpecialIsFiltered() {
        // Shingeki no Kyojin: Kanketsu-hen, Kouhen
        var kouhen = candidate(900, date(2023, 11, 5), prequel(51535, "SPECIAL", date(2023, 3, 4)));

        assertThat(recommended(Set.of(), kouhen)).isEmpty();
    }

    @Test
    void partialAndMissingDates() {
        assertThat(isPrequel(date(2019, null, null), date(2020, null, null))).isTrue();
        assertThat(isPrequel(date(2020, 1, null), date(2020, 2, null))).isTrue();
        assertThat(isPrequel(date(2020, 1, 1), date(2020, 1, 2))).isTrue();
        assertThat(isPrequel(date(2021, 1, 1), date(2020, 12, 31))).isFalse();
        assertThat(isPrequel(date(2020, 1, 1), date(2020, 1, 1))).isFalse();
        assertThat(isPrequel(date(2020, null, null), date(2020, 5, 1))).isFalse();
        assertThat(isPrequel(date(2020, 1, 1), date(2020, null, null))).isFalse();
        assertThat(isPrequel(date(2020, 1, null), date(2020, 1, 5))).isFalse();
        assertThat(isPrequel(date(null, 1, 1), date(2020, 1, 1))).isFalse();
        assertThat(isPrequel(null, date(2020, 1, 1))).isFalse();
        assertThat(isPrequel(null, null)).isFalse();
        assertThat(isPrequel(date(2020, null, null), date(null, null, null))).isTrue();
        assertThat(isPrequel(date(2020, null, null), null)).isTrue();
    }

    @Test
    void onlyAnimePrequelRelationsCount() {
        var before = date(2019, 1, 1);
        var after = date(2020, 1, 1);

        assertThat(RecommendationRanker.isRelevantPrequel("SEQUEL", "ANIME", "TV", before, after)).isFalse();
        assertThat(RecommendationRanker.isRelevantPrequel("PREQUEL", "MANGA", "MANGA", before, after)).isFalse();
    }

    @Test
    void prequelWithoutMalIdIsNeverCompleted() {
        var sequel = candidate(900, date(2020, 1, 1), prequel(null, "TV", date(2019, 1, 1)));

        assertThat(recommended(Set.of(1), sequel)).isEmpty();
    }

    @Test
    void toleratesNullRelationsEdgesAndNodes() {
        var noRelations = node(900, date(2020, 1, 1), null);
        var noEdges = node(901, date(2020, 1, 1), new Data.Relations(null));
        var holes = node(902, date(2020, 1, 1),
                new Data.Relations(Arrays.asList(null, new Data.Edge("PREQUEL", null))));

        assertThat(recommended(Set.of(), noRelations, noEdges, holes)).containsExactlyInAnyOrder(900, 901, 902);
    }

    @Test
    void filteredSequelsLeaveRoomUpToCant() {
        var sequel = candidate(900, date(2020, 1, 1), prequel(5, "TV", date(2019, 1, 1)));
        var media = media(sequel, candidate(901, null), candidate(902, null), candidate(903, null));

        var result = RecommendationRanker.rank(List.of(SEED), List.of(media), Set.of(), Set.of(), 2);

        assertThat(result).extracting(r -> r.anime().idMal()).containsExactly(901, 902);
    }

    private static boolean isPrequel(PartialDate prequel, PartialDate candidate) {
        return RecommendationRanker.isRelevantPrequel("PREQUEL", "ANIME", "TV", prequel, candidate);
    }

    private static List<Integer> recommended(Set<Integer> completed, Data.Node... nodes) {
        return RecommendationRanker.rank(List.of(SEED), List.of(media(nodes)), completed, completed, 20)
                .stream()
                .map(r -> r.anime().idMal())
                .toList();
    }

    private static com.graso.anitrack.recommendation.model.SeedMedia media(Data.Node... nodes) {
        return new AniListAnimeMapper().toSeedMedia(
                new Data.Media(1, List.of(), new Data.Recommendations(List.of(nodes))));
    }

    private static PartialDate date(Integer year, Integer month, Integer day) {
        return new PartialDate(year, month, day);
    }

    private static Data.Edge prequel(Integer idMal, String format, PartialDate start) {
        return new Data.Edge("PREQUEL", new Data.Related(idMal, "ANIME", format, start));
    }

    private static Data.Node candidate(int idMal, PartialDate start, Data.Edge... edges) {
        return node(idMal, start, new Data.Relations(List.of(edges)));
    }

    private static Data.Node node(int idMal, PartialDate start, Data.Relations relations) {
        return new Data.Node(10, new Data.Recommended(idMal, idMal, "ANIME", false, null, null, "TV", 80,
                List.of(), start, relations));
    }
}
