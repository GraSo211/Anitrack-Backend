package com.graso.anitrack.calendar;

import com.graso.anitrack.publiclist.PublicDataException;
import com.graso.anitrack.publiclist.PublicListClient;
import com.graso.anitrack.anime.model.AnimeReleasing;
import com.graso.anitrack.anime.model.MediaTitle;
import com.graso.anitrack.anime.service.AnimeService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Arma el calendario (RFC 5545) con los próximos episodios de lo que alguien está viendo. */
@Service
public class CalendarService {

    private static final DateTimeFormatter UTC =
            DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'").withZone(ZoneOffset.UTC);
    private static final Duration EPISODE = Duration.ofMinutes(30);
    private static final int MAX_LINE_BYTES = 75;

    private final PublicListClient publicListClient;
    private final AnimeService animeService;
    private final String siteUrl;

    public CalendarService(PublicListClient publicListClient, AnimeService animeService,
                           @Value("${application.frontend-url}") String frontendUrl) {
        this.publicListClient = publicListClient;
        this.animeService = animeService;
        this.siteUrl = frontendUrl.replaceAll("/+$", "");
    }

    public String buildFeed(String username) {
        Set<Integer> watching = publicListClient.findWatchingIds(username.toLowerCase(Locale.ROOT));
        StringBuilder ics = new StringBuilder();
        line(ics, "BEGIN:VCALENDAR");
        line(ics, "VERSION:2.0");
        line(ics, "PRODID:-//Anitrack//Episodios//ES");
        line(ics, "CALSCALE:GREGORIAN");
        line(ics, "METHOD:PUBLISH");
        line(ics, "X-WR-CALNAME:Anitrack: mis episodios");
        line(ics, "REFRESH-INTERVAL;VALUE=DURATION:PT6H");
        line(ics, "X-PUBLISHED-TTL:PT6H");
        for (AnimeReleasing anime : releasing()) {
            if (anime.idMal() != null && watching.contains(anime.idMal())) event(ics, anime);
        }
        line(ics, "END:VCALENDAR");
        return ics.toString();
    }

    /** Sin estrenos algo falló: un calendario vacío borraría los eventos de quien está suscripto. */
    private List<AnimeReleasing> releasing() {
        List<AnimeReleasing> releasing;
        try {
            releasing = animeService.getReleasingAnimes();
        } catch (RuntimeException e) {
            releasing = List.of();
        }
        if (releasing.isEmpty()) {
            throw new PublicDataException(HttpStatus.SERVICE_UNAVAILABLE, "No se pudieron cargar los estrenos");
        }
        return releasing;
    }

    private void event(StringBuilder ics, AnimeReleasing anime) {
        int episode = anime.nextAiringEpisode().episode();
        Instant start = Instant.ofEpochSecond(anime.nextAiringEpisode().airingAt());
        String url = siteUrl + "/anime/a-" + anime.id();

        line(ics, "BEGIN:VEVENT");
        line(ics, "UID:" + anime.id() + "-" + episode + "@anitrack.online");
        line(ics, "DTSTAMP:" + UTC.format(Instant.now()));
        line(ics, "DTSTART:" + UTC.format(start));
        line(ics, "DTEND:" + UTC.format(start.plus(EPISODE)));
        line(ics, "SUMMARY:" + escape(title(anime.title())) + " · Episodio " + episode);
        line(ics, "DESCRIPTION:" + escape(url));
        line(ics, "URL:" + url);
        line(ics, "TRANSP:TRANSPARENT");
        line(ics, "END:VEVENT");
    }

    private static String title(MediaTitle title) {
        if (title != null && title.english() != null) return title.english();
        return title != null && title.romaji() != null ? title.romaji() : "Anime";
    }

    private static String escape(String text) {
        return text.replace("\\", "\\\\").replace(";", "\\;").replace(",", "\\,").replaceAll("\\R", "\\\\n");
    }

    /** Las líneas de más de 75 bytes siguen en la próxima, que empieza con un espacio. */
    private static void line(StringBuilder ics, String text) {
        int bytes = 0;
        for (int codePoint : text.codePoints().toArray()) {
            String character = Character.toString(codePoint);
            int size = character.getBytes(StandardCharsets.UTF_8).length;
            if (bytes + size > MAX_LINE_BYTES) {
                ics.append("\r\n ");
                bytes = 1;
            }
            ics.append(character);
            bytes += size;
        }
        ics.append("\r\n");
    }
}
