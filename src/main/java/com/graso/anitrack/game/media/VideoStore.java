package com.graso.anitrack.game.media;

import com.github.benmanes.caffeine.cache.AsyncCache;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.github.benmanes.caffeine.cache.RemovalCause;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.core.io.buffer.DataBufferUtils;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.util.FileSystemUtils;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Flux;

import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * Videos de los openings, nítidos y difuminados, en una carpeta temporal. Todos sus problemas son
 * {@link MediaProcessingException}: sin video la ronda se puede jugar con el audio, así que nunca se anula.
 */
@Component
@Slf4j
public class VideoStore {

    public static final long MAX_SOURCE_BYTES = 100L * 1024 * 1024;

    private static final String CONTENT_TYPE = "video/mp4";
    private static final long STORE_BYTES = 300L * 1024 * 1024;
    private static final Duration DOWNLOAD_TIMEOUT = Duration.ofMinutes(5);
    /** Lo que espera un jugador si todavía se está preparando. */
    private static final int WAIT_SECONDS = 20;

    private record Versions(Path clear, Path blurred) {

        long bytes() {
            return clear.toFile().length() + blurred.toFile().length();
        }

        void delete() {
            clear.toFile().delete();
            blurred.toFile().delete();
        }
    }

    private final WebClient webClient;
    private final VideoTranscoder transcoder;
    private final boolean enabled;
    private final Path folder;
    private final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();
    /** De a uno: convertir ocupa el procesador. */
    private final Semaphore turn = new Semaphore(1);
    private final AsyncCache<String, Versions> ready;
    /** Los que fallaron hace poco: no se insiste en cada pedido. */
    private final Cache<String, Boolean> failed = Caffeine.newBuilder().maximumSize(1000).expireAfterWrite(Duration.ofMinutes(30)).build();

    public VideoStore(@Qualifier("gameMediaWebClient") WebClient webClient, VideoTranscoder transcoder,
                      @Value("${anitrack.games.videos:false}") boolean enabled) throws IOException {
        this.webClient = webClient;
        this.transcoder = transcoder;
        this.enabled = enabled;
        this.folder = Files.createTempDirectory("anitrack-videos");
        this.ready = Caffeine.newBuilder().executor(executor)
                .maximumWeight(STORE_BYTES).weigher((String url, Versions versions) -> (int) versions.bytes())
                .expireAfterAccess(Duration.ofDays(2))
                .evictionListener((String url, Versions versions, RemovalCause cause) -> {
                    if (versions != null) versions.delete();
                })
                .buildAsync();
    }

    /** Lo va preparando sin hacer esperar a nadie. */
    public void prepare(String sourceUrl) {
        versions(sourceUrl);
    }

    /** @throws MediaProcessingException si no se pudo preparar o todavía falta */
    public Media load(String sourceUrl, MediaKind kind) {
        try {
            Versions versions = versions(sourceUrl).get(WAIT_SECONDS, TimeUnit.SECONDS);
            return new Media(Files.readAllBytes(kind == MediaKind.BLURRED_VIDEO ? versions.blurred() : versions.clear()), CONTENT_TYPE);
        } catch (TimeoutException e) {
            throw new MediaProcessingException("El video todavía se está preparando");
        } catch (ExecutionException | IOException e) {
            throw new MediaProcessingException("No se pudo preparar el video: " + e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new MediaProcessingException("Espera interrumpida");
        }
    }

    /** Si el origen lo ofrece en este momento. Pide un solo byte: AnimeThemes rechaza los pedidos HEAD. */
    public boolean isPublished(String sourceUrl) {
        try {
            ResponseEntity<Void> response = webClient.get().uri(URI.create(sourceUrl))
                    .header(HttpHeaders.RANGE, "bytes=0-0").retrieve()
                    .toBodilessEntity().block(Duration.ofSeconds(10));
            return response != null && isVideo(response);
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** Un solo trabajo por video, aunque lo pidan varios a la vez; si falla, la caché lo olvida sola. */
    private CompletableFuture<Versions> versions(String sourceUrl) {
        return ready.get(sourceUrl, this::produce);
    }

    private Versions produce(String sourceUrl) {
        if (!enabled) {
            throw new MediaProcessingException("los videos están desactivados");
        }
        if (failed.getIfPresent(sourceUrl) != null) {
            throw new MediaProcessingException("falló hace poco");
        }
        turn.acquireUninterruptibly();
        Path source = null;
        Versions versions = null;
        try {
            source = Files.createTempFile(folder, "source", ".in");
            versions = new Versions(Files.createTempFile(folder, "clear", ".mp4"), Files.createTempFile(folder, "blurred", ".mp4"));
            download(sourceUrl, source);
            transcoder.transcode(source, versions.clear(), versions.blurred());
            return versions;
        } catch (IOException | RuntimeException e) {
            log.warn("No se pudo preparar un video: {}", e.toString());
            failed.put(sourceUrl, true);
            if (versions != null) versions.delete();
            throw new MediaProcessingException(e.getMessage());
        } finally {
            if (source != null) source.toFile().delete();
            turn.release();
        }
    }

    private void download(String sourceUrl, Path target) {
        ResponseEntity<Flux<DataBuffer>> response = webClient.get().uri(URI.create(sourceUrl)).retrieve()
                .toEntityFlux(DataBuffer.class).block(Duration.ofSeconds(15));
        if (response == null || response.getBody() == null) {
            throw new MediaProcessingException("respuesta sin video");
        }
        long length = response.getHeaders().getContentLength();
        if (!isVideo(response) || length <= 0 || length > MAX_SOURCE_BYTES) {
            response.getBody().subscribe(DataBufferUtils.releaseConsumer()).dispose();
            throw new MediaProcessingException("respuesta inesperada o demasiado grande");
        }
        DataBufferUtils.write(response.getBody(), target).block(DOWNLOAD_TIMEOUT);
    }

    private static boolean isVideo(ResponseEntity<?> response) {
        MediaType type = response.getHeaders().getContentType();
        return response.getStatusCode().is2xxSuccessful()
                && type != null && MediaKind.VIDEO.accepts(type.getType() + "/" + type.getSubtype());
    }

    @PreDestroy
    void close() throws IOException {
        executor.shutdownNow();
        FileSystemUtils.deleteRecursively(folder);
    }
}
