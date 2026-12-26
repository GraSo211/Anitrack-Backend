package com.graso.anitrack.recap;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;

import static com.graso.anitrack.recap.RecapSelection.Reason.*;
import static org.assertj.core.api.Assertions.assertThat;

class RecapSummaryTest {

    private static RecapEntry entry(int id, int premiere, String finishDate, String updatedAt) {
        return new RecapEntry(id, "A" + id, null, List.of("Drama", "Shounen"), List.of("Bones"), 12, 1500, false,
                "completed", 8, 7.5, premiere, 12, finishDate, updatedAt);
    }

    private static RecapEntry with(int id, String genre, String studio, int episodes, int seconds, int score, double mean) {
        return new RecapEntry(id, "A" + id, "c" + id, List.of(genre), List.of(studio), episodes, seconds, false,
                "completed", score, mean, 2026, episodes, null, "2026-05-01T00:00:00+00:00");
    }

    @Test
    void theFinishDateDecidesAndWithoutItThePremiere() {
        assertThat(RecapSelection.reasons(List.of(
                entry(1, 2010, "2026-02-01", "2026-02-01T00:00:00+00:00"),
                entry(2, 2026, null, "2026-02-01T00:00:00+00:00"),
                entry(3, 2026, "2027-01-02", "2027-01-02T00:00:00+00:00"),
                entry(4, 2010, null, "2026-02-01T00:00:00+00:00"),
                entry(5, 2010, "2023-04-01", "2026-02-01T00:00:00+00:00"),
                entry(6, 2010, null, "2025-02-01T00:00:00+00:00")), 2026))
                .containsEntry(1, SURE).containsEntry(2, SURE).containsEntry(3, OTHER)
                .containsEntry(4, MAYBE).containsEntry(5, OTHER).containsEntry(6, OTHER);
    }

    @Test
    void aBulkUpdateSuggestsNothing() {
        List<RecapEntry> list = new ArrayList<>(IntStream.range(0, 30)
                .mapToObj(id -> entry(id, 2010, null, "2026-11-28T10:00:00+00:00")).toList());
        list.add(entry(99, 2010, null, "2026-11-29T10:00:00+00:00"));

        assertThat(RecapSelection.reasons(list, 2026)).containsEntry(0, OTHER).containsEntry(99, MAYBE);
    }

    @Test
    void onlyCompletedAnimeThatAreNotAdultCount() {
        var adult = new RecapEntry(1, "X", null, List.of(), List.of(), 1, 60, true, "completed", 9, 7, 2026, 1, null, null);
        var watching = new RecapEntry(2, "Y", null, List.of(), List.of(), 1, 60, false, "watching", 9, 7, 2026, 1, null, null);
        assertThat(RecapSelection.reasons(List.of(adult, watching), 2026)).isEmpty();
    }

    @Test
    void addsUpTheYear() {
        var summary = RecapSummary.of(List.of(
                with(1, "Drama", "Bones", 12, 1500, 9, 8.0),
                with(2, "Drama", "Bones", 24, 1500, 7, 8.5),
                with(3, "Sports", "MAPPA", 1, 7200, 0, 9.0),
                with(4, "Shounen", "TMS", 10, 1500, 5, 0)));

        assertThat(summary.animes()).isEqualTo(4);
        assertThat(summary.episodes()).isEqualTo(47);
        assertThat(summary.minutes()).isEqualTo((46 * 1500 + 7200) / 60);
        assertThat(summary.genres()).extracting(RecapSummary.Count::name).as("sin demografías").containsExactly("Drama", "Sports");
        assertThat(summary.genres().getFirst().count()).isEqualTo(2);
        assertThat(summary.studio().name()).isEqualTo("Bones");
        assertThat(summary.studio().animes()).extracting(RecapSummary.Title::id).containsExactly(1, 2);
        assertThat(summary.topRated()).extracting(RecapSummary.Title::id).containsExactly(1, 2, 4);
        assertThat(summary.longest().id()).isEqualTo(2);
        assertThat(summary.scores()).as("hacen falta al menos tres con las dos notas").isNull();
    }

    @Test
    void comparesScoresOnlyWhereBothExist() {
        var scores = RecapSummary.of(List.of(
                with(1, "Drama", "A", 12, 1500, 9, 8.0), with(2, "Drama", "B", 12, 1500, 7, 8.5),
                with(3, "Drama", "C", 12, 1500, 8, 7.5), with(4, "Drama", "D", 12, 1500, 0, 2.0))).scores();

        assertThat(scores.mine()).isEqualTo(8.0);
        assertThat(scores.community()).isEqualTo(8.0);
    }

    @Test
    void leavesOutWhatHasTooLittleData() {
        var summary = RecapSummary.of(List.of(new RecapEntry(1, "X", null, List.of(), List.of("Solo"), 0, 0, false,
                "completed", 0, 0, 2026, 0, null, null)));

        assertThat(summary.animes()).isEqualTo(1);
        assertThat(summary.genres()).isEmpty();
        assertThat(summary.studio()).isNull();
        assertThat(summary.longest()).isNull();
        assertThat(summary.topRated()).isEmpty();
    }
}
