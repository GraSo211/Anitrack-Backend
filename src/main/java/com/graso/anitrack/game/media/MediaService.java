package com.graso.anitrack.game.media;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.graso.anitrack.game.GameClock;
import com.graso.anitrack.game.model.MediaAsset;
import com.graso.anitrack.game.play.RoundVoider;
import com.graso.anitrack.game.repository.MediaAssetRepository;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;

import java.net.URI;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.util.Collection;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.Queue;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.regex.Pattern;

/** Descarga los archivos de los retos y los entrega sin revelar de dónde salen. */
@Service
public class MediaService {

    public static final int MAX_BYTES = 5 * 1024 * 1024;

    private static final Set<String> HOSTS = Set.of("s4.anilist.co", "a.animethemes.moe", "v.animethemes.moe");
    private static final Set<String> HOST_SUFFIXES = Set.of(".ak.crunchyroll.com");
    private static final long CACHE_BYTES = 50L * 1024 * 1024;
    private static final long SONGS_BYTES = 20L * 1024 * 1024;
    private static final Pattern TOKEN = Pattern.compile("[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}");
    private static final int PREPARED_TOGETHER = 3;
    private static final int FAILURES_TO_VOID = 3;
    private static final Duration BETWEEN_FAILURES = Duration.ofMinutes(5);

    private record Failures(int count, Instant last) {
    }

    private final WebClient webClient;
    private final MediaAssetRepository repository;
    private final RoundVoider roundVoider;
    private final GameClock clock;
    private final AudioClipper clipper;
    private final VideoStore videos;
    private final Cache<UUID, Media> cache = Caffeine.newBuilder()
            .maximumWeight(CACHE_BYTES).weigher((UUID token, Media media) -> media.bytes().length)
            .expireAfterAccess(Duration.ofDays(1)).build();
    /** Canciones enteras, por poco tiempo: los recortes de una misma canción se piden seguidos. */
    private final Cache<String, Media> songs = Caffeine.newBuilder()
            .maximumWeight(SONGS_BYTES).weigher((String url, Media media) -> media.bytes().length)
            .expireAfterWrite(Duration.ofMinutes(5)).build();
    private final Cache<UUID, Failures> failures = Caffeine.newBuilder().expireAfterWrite(Duration.ofMinutes(30)).build();

    public MediaService(@Qualifier("gameMediaWebClient") WebClient webClient, MediaAssetRepository repository,
                        RoundVoider roundVoider, GameClock clock, AudioClipper clipper, VideoStore videos) {
        this.webClient = webClient;
        this.repository = repository;
        this.roundVoider = roundVoider;
        this.clock = clock;
        this.clipper = clipper;
        this.videos = videos;
    }

    public UUID register(String sourceUrl, MediaKind kind) {
        requireKnownHost(sourceUrl);
        return repository.save(new MediaAsset(sourceUrl, kind, null)).getToken();
    }

    /** Los primeros segundos de una canción. */
    public UUID registerClip(String sourceUrl, int seconds) {
        requireKnownHost(sourceUrl);
        return repository.save(new MediaAsset(sourceUrl, MediaKind.AUDIO, seconds)).getToken();
    }

    /** Como {@link #registerClip}, pero reutiliza el recorte si ya existe. No sirve para un reto: se podría reconocer. */
    public UUID sharedClip(String sourceUrl, int seconds) {
        return repository.findFirstBySourceUrlAndClipSeconds(sourceUrl, seconds).map(MediaAsset::getToken)
                .orElseGet(() -> registerClip(sourceUrl, seconds));
    }

    /** Para un jugador: si el archivo falla varias veces separadas, su ronda se anula. */
    public Media load(UUID token) {
        try {
            Media media = fetch(token);
            failures.invalidate(token);
            return media;
        } catch (MediaProcessingException e) {
            throw e; // problema de este servidor, no del archivo: no anula nada
        } catch (MediaUnavailableException e) {
            registerFailure(token);
            throw e;
        }
    }

    /** Deja descargados los archivos de unas rondas: así una caída del origen durante el día no afecta a nadie. */
    public void warm(Collection<String> payloads) {
        payloads.stream().flatMap(p -> TOKEN.matcher(p).results()).map(m -> UUID.fromString(m.group())).distinct()
                .filter(token -> cache.getIfPresent(token) == null).forEach(this::prepare);
    }

    /** Los videos se preparan aparte: tardan demasiado para esperarlos. */
    private void prepare(UUID token) {
        Optional<MediaAsset> video = repository.findById(token).filter(asset -> asset.getKind().isVideo());
        if (video.isPresent()) {
            videos.prepare(video.get().getSourceUrl());
        } else {
            isReachable(token);
        }
    }

    /** Va preparando unos recortes en ese orden, varios a la vez y sin hacer esperar a nadie. */
    public void prepare(List<UUID> tokens) {
        Queue<UUID> pending = new ConcurrentLinkedQueue<>(tokens);
        for (int i = 0; i < Math.min(PREPARED_TOGETHER, tokens.size()); i++) {
            Thread.ofVirtual().name("recap-music").start(() -> prepareAll(pending));
        }
    }

    private void prepareAll(Queue<UUID> pending) {
        for (UUID token = pending.poll(); token != null; token = pending.poll()) {
            try {
                if (cache.getIfPresent(token) == null) isReachable(token);
            } catch (RuntimeException e) {
                // se intenta de nuevo cuando alguien lo pida
            }
        }
    }

    /** Para elegir material: solo comprueba, no cuenta como falla. */
    public boolean isReachable(UUID token) {
        try {
            fetch(token);
            return true;
        } catch (MediaUnavailableException | MediaNotFoundException e) {
            return false;
        }
    }

    /** Para elegir un video: comprueba que exista sin descargarlo ni prepararlo. */
    public boolean isPublished(UUID token) {
        return repository.findById(token).filter(asset -> videos.isPublished(asset.getSourceUrl())).isPresent();
    }

    /** Huella del contenido, para detectar archivos repetidos; vacía si no carga. */
    public Optional<String> fingerprint(UUID token) {
        try {
            return Optional.of(HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(fetch(token).bytes())));
        } catch (MediaUnavailableException | MediaNotFoundException e) {
            return Optional.empty();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private Media fetch(UUID token) {
        Media cached = cache.getIfPresent(token);
        if (cached != null) {
            return cached;
        }
        MediaAsset asset = repository.findById(token).orElseThrow(MediaNotFoundException::new);
        if (asset.getKind().isVideo()) {
            return videos.load(asset.getSourceUrl(), asset.getKind()); // en disco: no caben en memoria
        }
        // get() de Caffeine: varios jugadores a la vez provocan una sola descarga
        return cache.get(token, t -> produce(asset));
    }

    private Media produce(MediaAsset asset) {
        if (asset.getClipSeconds() == null) {
            return download(asset);
        }
        Media song = songs.get(asset.getSourceUrl(), url -> download(asset));
        return new Media(clipper.clip(song.bytes(), asset.getClipSeconds()), "audio/mpeg");
    }

    private Media download(MediaAsset asset) {
        requireKnownHost(asset.getSourceUrl());
        ResponseEntity<byte[]> response;
        try {
            response = webClient.get().uri(URI.create(asset.getSourceUrl())).retrieve()
                    .toEntity(byte[].class).block(Duration.ofSeconds(10));
        } catch (RuntimeException e) {
            throw new MediaUnavailableException(asset.getToken() + ": " + e.getMessage());
        }
        if (response == null || !response.getStatusCode().is2xxSuccessful() || response.getBody() == null) {
            throw new MediaUnavailableException(asset.getToken() + ": respuesta sin archivo");
        }
        MediaType type = response.getHeaders().getContentType();
        String contentType = type == null ? "" : type.getType() + "/" + type.getSubtype();
        if (!asset.getKind().accepts(contentType)) {
            throw new MediaUnavailableException(asset.getToken() + ": tipo inesperado " + contentType);
        }
        return new Media(response.getBody(), contentType);
    }

    private void registerFailure(UUID token) {
        Instant now = clock.now();
        Failures updated = failures.asMap().compute(token, (t, previous) ->
                previous == null ? new Failures(1, now)
                        : previous.last().plus(BETWEEN_FAILURES).isAfter(now) ? previous
                        : new Failures(previous.count() + 1, now));
        if (updated.count() >= FAILURES_TO_VOID) {
            failures.invalidate(token);
            roundVoider.voidRoundsUsing(token);
        }
    }

    private static void requireKnownHost(String url) {
        URI uri;
        try {
            uri = URI.create(url);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Dirección de archivo inválida");
        }
        String host = uri.getHost();
        boolean known = host != null && (HOSTS.contains(host) || HOST_SUFFIXES.stream().anyMatch(host::endsWith));
        if (!"https".equals(uri.getScheme()) || !known || uri.getUserInfo() != null || uri.getPort() != -1) {
            throw new IllegalArgumentException("Origen de archivo no permitido");
        }
    }
}
