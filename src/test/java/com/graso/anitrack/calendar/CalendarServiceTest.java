package com.graso.anitrack.calendar;

import com.graso.anitrack.publiclist.PublicDataException;
import com.graso.anitrack.publiclist.PublicListClient;
import com.graso.anitrack.anime.model.AiringSchedule;
import com.graso.anitrack.anime.model.AnimeReleasing;
import com.graso.anitrack.anime.model.MediaTitle;
import com.graso.anitrack.anime.service.AnimeService;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class CalendarServiceTest {

    // 2026-12-28T15:00:00Z
    private static final int AIRING_AT = 1798470000;

    private final PublicListClient lists = mock(PublicListClient.class);
    private final AnimeService animes = mock(AnimeService.class);
    private final CalendarService service = new CalendarService(lists, animes, "https://anitrack.online/");

    private static AnimeReleasing releasing(int id, Integer idMal, String romaji, String english) {
        return new AnimeReleasing(id, idMal, new MediaTitle(romaji, english), null,
                new AiringSchedule(9, AIRING_AT, 0, 5, id));
    }

    private String feed(Set<Integer> watching, AnimeReleasing... releasing) {
        when(lists.findWatchingIds("graso")).thenReturn(watching);
        when(animes.getReleasingAnimes()).thenReturn(List.of(releasing));
        return service.buildFeed("Graso");
    }

    @Test
    void onlyHasTheEpisodesOfWatchedAnimes() {
        String feed = feed(Set.of(20), releasing(1, 20, "Naruto", null), releasing(2, 21, "Otro", null),
                releasing(3, null, "Sin MAL", null));

        assertThat(feed).startsWith("BEGIN:VCALENDAR\r\nVERSION:2.0\r\n").endsWith("END:VCALENDAR\r\n");
        assertThat(feed.split("BEGIN:VEVENT")).hasSize(2);
        assertThat(feed).contains("UID:1-5@anitrack.online\r\n", "DTSTART:20261228T150000Z\r\n",
                "DTEND:20261228T153000Z\r\n", "SUMMARY:Naruto · Episodio 5\r\n",
                "URL:https://anitrack.online/anime/a-1\r\n", "TRANSP:TRANSPARENT\r\n");
    }

    @Test
    void escapesTitlesAndPrefersEnglish() {
        assertThat(feed(Set.of(20), releasing(1, 20, "x", "A, B; C\\D\nE")))
                .contains("SUMMARY:A\\, B\\; C\\\\D\\nE · Episodio 5\r\n");
    }

    @Test
    void foldsLongLinesWithoutBreakingCharacters() {
        String title = "進撃の巨人😀".repeat(20);
        String feed = feed(Set.of(20), releasing(1, 20, title, null));

        assertThat(feed.split("\r\n")).allSatisfy(line ->
                assertThat(line.getBytes(StandardCharsets.UTF_8).length).isLessThanOrEqualTo(75));
        assertThat(feed.replace("\r\n ", "")).contains("SUMMARY:" + title + " · Episodio 5\r\n");
    }

    @Test
    void aListWithoutUpcomingEpisodesIsAnEmptyCalendar() {
        assertThat(feed(Set.of(), releasing(1, 20, "Naruto", null))).doesNotContain("VEVENT").contains("END:VCALENDAR");
    }

    @Test
    void withoutScheduleItFailsInsteadOfClearingTheCalendar() {
        assertThatThrownBy(() -> feed(Set.of(20))).isInstanceOfSatisfying(PublicDataException.class,
                e -> assertThat(e.getStatus()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE));
    }

    @Test
    void aFailingScheduleIsUnavailable() {
        when(lists.findWatchingIds("graso")).thenReturn(Set.of(20));
        when(animes.getReleasingAnimes()).thenThrow(new IllegalStateException("AniList"));
        assertThatThrownBy(() -> service.buildFeed("graso")).isInstanceOf(PublicDataException.class);
    }
}
