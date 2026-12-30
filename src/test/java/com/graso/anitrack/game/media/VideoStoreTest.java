package com.graso.anitrack.game.media;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.core.io.buffer.DefaultDataBufferFactory;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class VideoStoreTest {

    private static final String URL = "https://v.animethemes.moe/OP1.webm";
    @TempDir static Path dir;
    private static byte[] source;

    private final AtomicInteger downloads = new AtomicInteger();
    private String contentType = "video/webm";
    private byte[] body;
    private long length;
    private VideoStore store;

    /** Tres segundos en VP9 y Opus, como los de AnimeThemes, con el nombre de la canción en los datos. */
    @BeforeAll
    static void makeVideo() throws Exception {
        assumeTrue(run("ffmpeg", "-version") != null && run("ffmpeg", "-hide_banner", "-encoders").contains("libvpx-vp9"),
                "ffmpeg no está instalado");
        Path file = dir.resolve("source.webm");
        run("ffmpeg", "-y", "-v", "error", "-f", "lavfi", "-i", "testsrc2=size=1280x720:rate=24:duration=3", "-f", "lavfi", "-i", "sine=duration=3",
                "-metadata", "title=SECRETO", "-c:v", "libvpx-vp9", "-deadline", "realtime", "-cpu-used", "8", "-c:a", "libopus", file.toString());
        source = Files.readAllBytes(file);
    }

    @BeforeEach
    void setUp() throws Exception {
        body = source;
        length = source.length;
        WebClient client = WebClient.builder().exchangeFunction(request -> {
            if (request.method() != HttpMethod.GET) return Mono.just(ClientResponse.create(HttpStatus.FORBIDDEN).build());
            if (request.headers().getFirst("Range") == null) downloads.incrementAndGet();
            return Mono.just(ClientResponse.create(HttpStatus.OK).header("Content-Type", contentType)
                    .header("Content-Length", String.valueOf(length))
                    .body(Flux.defer(() -> Flux.just(new DefaultDataBufferFactory().wrap(body)))).build());
        }).build();
        store = new VideoStore(client, new VideoTranscoder(), true);
    }

    @AfterEach
    void tearDown() throws Exception {
        store.close();
    }

    @Test
    void disabledItNeverDownloadsNorConverts() throws Exception {
        VideoStore disabled = new VideoStore(null, null, false);
        assertThatThrownBy(() -> disabled.load(URL, MediaKind.VIDEO)).isInstanceOf(MediaProcessingException.class);
        disabled.close();
    }

    @Test
    void makesAClearAndABlurredVersionFromOneDownload() throws Exception {
        Media clear = store.load(URL, MediaKind.VIDEO);
        Media blurred = store.load(URL, MediaKind.BLURRED_VIDEO);

        assertThat(downloads).hasValue(1);
        assertThat(clear.contentType()).isEqualTo("video/mp4");
        assertThat(probe(clear)).contains("h264", "aac", "height=480").doesNotContain("SECRETO");
        assertThat(probe(blurred)).contains("h264", "aac", "height=36").doesNotContain("SECRETO");
        for (Media media : List.of(clear, blurred)) {
            assertThat(new String(media.bytes(), StandardCharsets.ISO_8859_1)).doesNotContain("SECRETO");
        }
    }

    @Test
    void doesNotInsistOnAVideoThatFailed() {
        body = "no es un video".getBytes();
        length = body.length;
        for (int i = 0; i < 2; i++) {
            assertThatThrownBy(() -> store.load(URL, MediaKind.VIDEO)).isInstanceOf(MediaProcessingException.class);
        }
        assertThat(downloads).hasValue(1);
    }

    @Test
    void rejectsOtherTypesAndHugeFiles() {
        assertThat(store.isPublished(URL)).isTrue();
        length = VideoStore.MAX_SOURCE_BYTES + 1;
        assertThatThrownBy(() -> store.load(URL, MediaKind.VIDEO)).isInstanceOf(MediaProcessingException.class);
        length = 10;
        contentType = "text/html";
        assertThat(store.isPublished(URL)).isFalse();
    }

    private static String probe(Media media) throws Exception {
        Path file = Files.write(dir.resolve("probe.mp4"), media.bytes());
        return run("ffprobe", "-v", "error", "-show_entries", "stream=codec_name,height:format_tags:stream_tags", "-of", "default=nw=1", file.toString());
    }

    private static String run(String... command) {
        try {
            Process process = new ProcessBuilder(command).redirectErrorStream(true).start();
            process.getOutputStream().close();
            String output = new String(process.getInputStream().readAllBytes());
            process.waitFor();
            return output;
        } catch (Exception e) {
            return null;
        }
    }
}
