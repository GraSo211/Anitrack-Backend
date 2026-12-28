package com.graso.anitrack.game.material;

import com.graso.anitrack.game.media.VideoStore;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;

import java.time.Duration;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** Openings publicados por AnimeThemes. Sus términos solo permiten uso no comercial. */
@Component
public class AnimeThemesClient {

    /** @param videoUrl {@code null} si ninguno sirve */
    public record Opening(String song, String artist, String audioUrl, String videoUrl) {
    }

    private static final int MAX_ARTISTS = 3;
    private static final int MIN_RESOLUTION = 480;
    /** Primero sin créditos ni letras encima; después, el más liviano que se vea bien. */
    private static final Comparator<Video> BEST_VIDEO = Comparator.comparing(Video::nc).reversed()
            .thenComparing(v -> v.subbed() || v.lyrics())
            .thenComparing(v -> v.resolution() == null || v.resolution() < MIN_RESOLUTION)
            .thenComparingLong(Video::size);
    private static final String THEMES = """
            {
                animethemes {
                  type sequence
                  group { name }
                  song { title { romaji } performances { alias artist { name { main } } } }
                  animethemeentries { spoiler nsfw videos { nodes { link size resolution nc subbed lyrics overlap audio { link size } } } }
                }
            }
            """;
    private static final String QUERY = "query ($id: [Int!]) { findAnimeByExternalSite(site: ANILIST, id: $id) " + THEMES + "}";

    private record Response(Data data, List<Object> errors) {
    }

    private record ManyResponse(Map<String, List<Anime>> data) {
    }

    private record Data(List<Anime> findAnimeByExternalSite) {
    }

    private record Anime(List<Theme> animethemes) {
    }

    private record Theme(String type, Integer sequence, Object group, Song song, List<Entry> animethemeentries) {
    }

    private record Song(Title title, List<Performance> performances) {
    }

    private record Title(String romaji) {
    }

    private record Performance(String alias, Artist artist) {
    }

    private record Artist(Name name) {
    }

    private record Name(String main) {
    }

    private record Entry(boolean spoiler, boolean nsfw, Videos videos) {
    }

    private record Videos(List<Video> nodes) {
    }

    private record Video(String link, long size, Integer resolution, boolean nc, boolean subbed, boolean lyrics,
                         String overlap, Audio audio) {
    }

    private record Audio(String link, int size) {
    }

    private final WebClient webClient;

    public AnimeThemesClient(@Qualifier("animeThemesWebClient") WebClient webClient) {
        this.webClient = webClient;
    }

    /**
     * El primer opening del anime, el más conocido, sin diálogos encima ni versiones alternativas.
     *
     * @throws RuntimeException si el servicio falla: no significa que el anime no tenga openings
     */
    public Optional<Opening> findFirstOpening(int anilistId, int maxBytes) {
        Response response = webClient.post().bodyValue(Map.of("query", QUERY, "variables", Map.of("id", List.of(anilistId))))
                .retrieve().bodyToMono(Response.class).block(Duration.ofSeconds(15));
        if (response == null || response.data() == null || response.data().findAnimeByExternalSite() == null) {
            throw new IllegalStateException("AnimeThemes no devolvió datos");
        }
        return firstOpening(response.data().findAnimeByExternalSite(), maxBytes);
    }

    /** Como {@link #findFirstOpening} para varios animes, en una sola consulta. Los que no tienen no aparecen. */
    public Map<Integer, Opening> findFirstOpenings(List<Integer> anilistIds, int maxBytes) {
        String query = anilistIds.stream().distinct()
                .map(id -> "a" + id + ": findAnimeByExternalSite(site: ANILIST, id: [" + id + "]) " + THEMES)
                .collect(Collectors.joining("\n", "{", "}"));
        ManyResponse response = webClient.post().bodyValue(Map.of("query", query))
                .retrieve().bodyToMono(ManyResponse.class).block(Duration.ofSeconds(15));
        if (response == null || response.data() == null) {
            throw new IllegalStateException("AnimeThemes no devolvió datos");
        }
        Map<Integer, Opening> openings = new HashMap<>();
        for (int id : anilistIds) {
            List<Anime> anime = response.data().get("a" + id);
            if (anime != null) firstOpening(anime, maxBytes).ifPresent(opening -> openings.put(id, opening));
        }
        return openings;
    }

    private static Optional<Opening> firstOpening(List<Anime> found, int maxBytes) {
        return found.stream()
                .flatMap(anime -> orEmpty(anime.animethemes()))
                .filter(t -> "OP".equals(t.type()) && t.group() == null)
                .filter(t -> t.song() != null && t.song().title() != null && t.song().title().romaji() != null)
                .sorted(Comparator.comparing(Theme::sequence, Comparator.nullsFirst(Comparator.naturalOrder())))
                .flatMap(t -> cleanAudio(t, maxBytes).limit(1)
                        .map(url -> new Opening(t.song().title().romaji(), artist(t.song()), url, cleanVideo(t))))
                .findFirst();
    }

    private static Stream<String> cleanAudio(Theme theme, int maxBytes) {
        return cleanVideos(theme)
                .filter(v -> v.audio() != null && v.audio().link() != null && v.audio().size() <= maxBytes)
                .map(v -> v.audio().link());
    }

    private static String cleanVideo(Theme theme) {
        return cleanVideos(theme).filter(v -> v.link() != null && v.size() <= VideoStore.MAX_SOURCE_BYTES)
                .min(BEST_VIDEO).map(Video::link).orElse(null);
    }

    private static Stream<Video> cleanVideos(Theme theme) {
        return orEmpty(theme.animethemeentries())
                .filter(e -> !e.spoiler() && !e.nsfw() && e.videos() != null)
                .flatMap(e -> orEmpty(e.videos().nodes()))
                .filter(v -> "NONE".equals(v.overlap()));
    }

    /** {@code null} si no se sabe quién la canta. */
    private static String artist(Song song) {
        String names = orEmpty(song.performances())
                .map(p -> p.alias() != null ? p.alias() : p.artist() == null || p.artist().name() == null ? null : p.artist().name().main())
                .filter(Objects::nonNull).distinct().limit(MAX_ARTISTS).collect(Collectors.joining(", "));
        return names.isEmpty() ? null : names;
    }

    private static <T> Stream<T> orEmpty(List<T> values) {
        return values == null ? Stream.empty() : values.stream();
    }
}
