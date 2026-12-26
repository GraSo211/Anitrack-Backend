package com.graso.anitrack.profile;

import com.graso.anitrack.publiclist.PublicListEntry;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

class ListSummaryTest {

    private static PublicListEntry entry(int id, String status, int score, int watched, String updated, String... genres) {
        return new PublicListEntry(id, "Anime " + id, "l" + id, List.of(genres), 12, 1440, false, status, score, watched, updated);
    }

    @Test
    void addsUpTheList() {
        var summary = ListSummary.of(List.of(
                entry(1, "completed", 9, 12, "2026-01-01", "Action", "Drama"),
                entry(2, "watching", 0, 3, "2026-01-02", "Action"),
                entry(3, "on_hold", 6, 5, "2026-01-03"),
                entry(4, "dropped", 0, 0, "2026-01-04"),
                entry(5, "plan_to_watch", 0, 0, "2026-01-05", "Drama")), List.of());

        assertThat(summary.statistics()).isEqualTo(new ListSummary.Statistics(1, 1, 1, 1, 1, 5, 20, 0.3, 7.5));
        assertThat(summary.scores()).containsExactly(0, 0, 0, 0, 0, 1, 0, 0, 1, 0);
        assertThat(summary.genres()).containsExactly(new ListSummary.GenreCount("Action", 2, 66.7),
                new ListSummary.GenreCount("Drama", 2, 66.7));
        assertThat(summary.topRated()).extracting(ListSummary.Title::id).containsExactly(1, 3);
        assertThat(summary.watching()).containsExactly(new ListSummary.Title(2, "Anime 2", "l2", 0, 3, 12));
    }

    @Test
    void leavesAdultAnimeOut() {
        var adult = new PublicListEntry(9, "X", "l", List.of("Hentai"), 2, 1440, true, "completed", 10, 2, "2026");
        var summary = ListSummary.of(List.of(adult), List.of(9));
        assertThat(summary.statistics().numTotal()).isZero();
        assertThat(summary.genres()).isEmpty();
        assertThat(summary.topRated()).isEmpty();
        assertThat(summary.favorites()).isEmpty();
    }

    @Test
    void limitsTheShowcasesAndPutsTheLatestFirst() {
        var summary = ListSummary.of(IntStream.rangeClosed(10, 39)
                .mapToObj(i -> entry(i, "watching", 8, 1, "2026-01-" + i, "G" + i)).toList(), List.of());
        assertThat(summary.topRated()).hasSize(6);
        assertThat(summary.genres()).hasSize(6);
        assertThat(summary.watching()).hasSize(6).first().extracting(ListSummary.Title::id).isEqualTo(39);
    }

    @Test
    void anEmptyListHasNoAverage() {
        assertThat(ListSummary.of(List.of(), List.of()).statistics()).isEqualTo(new ListSummary.Statistics(0, 0, 0, 0, 0, 0, 0, 0, 0));
    }

    @Test
    void favoritesKeepTheirOrderAndSkipWhatLeftTheList() {
        var list = List.of(entry(1, "completed", 5, 12, "2026"), entry(2, "completed", 9, 12, "2026"));
        assertThat(ListSummary.of(list, List.of(2, 99, 1)).favorites()).extracting(ListSummary.Title::id).containsExactly(2, 1);
    }
}
