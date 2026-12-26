package com.graso.anitrack.recap;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.graso.anitrack.game.material.AnimeThemesClient;
import com.graso.anitrack.game.material.AnimeThemesClient.Opening;
import com.graso.anitrack.game.media.MediaService;
import com.graso.anitrack.game.play.MalIdentityResolver;
import com.graso.anitrack.publiclist.PublicDataException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** Los openings de los animes del recap, para acompañar sus tarjetas. */
@Service
@RequiredArgsConstructor
@Slf4j
public class RecapMusicService {

    /** Distinto de los que usan los juegos: sus recortes no se comparten. */
    private static final int CLIP_SECONDS = 40;

    /** {@code token} se pide en /games/media. */
    public record Track(int anilistId, String song, String artist, UUID token) {
    }

    private final MalIdentityResolver identityResolver;
    private final AnimeThemesClient animeThemes;
    private final MediaService mediaService;
    /** También recuerda qué animes no tienen opening. */
    private final Cache<Integer, Optional<Opening>> openings = Caffeine.newBuilder()
            .maximumSize(5000).expireAfterWrite(Duration.ofDays(1)).build();

    public List<Track> find(String token, List<Integer> anilistIds) {
        identityResolver.resolve(token);
        List<Integer> ids = anilistIds.stream().distinct().toList();
        List<Integer> unknown = ids.stream().filter(id -> openings.getIfPresent(id) == null).toList();
        if (!unknown.isEmpty()) {
            Map<Integer, Opening> found = ask(unknown);
            unknown.forEach(id -> openings.put(id, Optional.ofNullable(found.get(id))));
        }
        List<Track> tracks = ids.stream().flatMap(id -> openings.get(id, missing -> Optional.empty()).stream()
                .map(opening -> new Track(id, opening.song(), opening.artist(),
                        mediaService.sharedClip(opening.audioUrl(), CLIP_SECONDS)))).toList();
        mediaService.prepare(tracks.stream().map(Track::token).toList());
        return tracks;
    }

    private Map<Integer, Opening> ask(List<Integer> anilistIds) {
        try {
            return animeThemes.findFirstOpenings(anilistIds, MediaService.MAX_BYTES);
        } catch (RuntimeException e) {
            log.warn("No se pudieron leer los openings del recap: {}", e.toString());
            throw new PublicDataException(HttpStatus.SERVICE_UNAVAILABLE, "AnimeThemes no responde");
        }
    }
}
