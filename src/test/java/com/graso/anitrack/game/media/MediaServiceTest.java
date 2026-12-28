package com.graso.anitrack.game.media;

import com.graso.anitrack.game.GameIntegrationTest;
import com.graso.anitrack.game.GameJson;
import com.graso.anitrack.game.engine.*;
import com.graso.anitrack.game.model.*;
import com.graso.anitrack.game.play.RoundVoider;
import com.graso.anitrack.game.repository.MediaAssetRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.buffer.DefaultDataBufferFactory;
import org.springframework.http.HttpStatus;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.ExchangeStrategies;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.*;

class MediaServiceTest extends GameIntegrationTest {

    private static final String URL = "https://s4.anilist.co/file/anilistcdn/character/large/b1.png";
    @Autowired MediaAssetRepository assets;
    @Autowired RoundVoider voider;

    private HttpStatus status;
    private String contentType;
    private byte[] body;
    private int requests;
    private MediaService service;
    private final AudioClipper clipper = mock(AudioClipper.class);
    private final VideoStore videos = mock(VideoStore.class);

    @BeforeEach
    void setUp() {
        status = HttpStatus.OK;
        contentType = "image/png";
        body = new byte[]{1, 2, 3};
        requests = 0;
        WebClient client = WebClient.builder()
                .exchangeStrategies(ExchangeStrategies.builder().codecs(c -> c.defaultCodecs().maxInMemorySize(MediaService.MAX_BYTES)).build())
                .exchangeFunction(request -> {
                    requests++;
                    return Mono.just(ClientResponse.create(status, ExchangeStrategies.builder()
                                    .codecs(c -> c.defaultCodecs().maxInMemorySize(MediaService.MAX_BYTES)).build())
                            .header("Content-Type", contentType).header("Location", "https://evil.test/x").header("X-Origin", "secreto")
                            .body(Flux.just(new DefaultDataBufferFactory().wrap(body))).build());
                }).build();
        service = new MediaService(client, assets, voider, gameClock, clipper, videos);
    }

    @Test
    void servesAndCachesFiles() {
        UUID token = service.register(URL, MediaKind.IMAGE);
        assertThat(service.load(token)).returns("image/png", Media::contentType);
        assertThat(service.load(token).bytes()).containsExactly(1, 2, 3);
        assertThat(requests).isEqualTo(1);
    }

    @Test
    void onlyDownloadsFromKnownHosts() {
        for (String url : List.of("https://evil.test/a.png", "http://s4.anilist.co/a.png", "https://s4.anilist.co.evil.test/a.png",
                "https://evilak.crunchyroll.com/a.png", "https://user@evil.test/a.png", "file:///etc/passwd", "https://127.0.0.1/a", "no es url")) {
            assertThatThrownBy(() -> service.register(url, MediaKind.IMAGE)).as(url).isInstanceOf(IllegalArgumentException.class);
        }
        service.register("https://img1.ak.crunchyroll.com/i/spire1-tmb/a.jpg", MediaKind.IMAGE);
        service.register("https://a.animethemes.moe/a.ogg", MediaKind.AUDIO);
    }

    @Test
    void rejectsRedirectsUnexpectedTypesAndHugeFiles() {
        UUID token = service.register(URL, MediaKind.IMAGE);
        status = HttpStatus.FOUND;
        assertThatThrownBy(() -> service.load(token)).isInstanceOf(MediaUnavailableException.class);
        status = HttpStatus.OK;
        contentType = "text/html";
        assertThatThrownBy(() -> service.load(token)).isInstanceOf(MediaUnavailableException.class);
        contentType = "image/svg+xml";
        assertThatThrownBy(() -> service.load(token)).isInstanceOf(MediaUnavailableException.class);
        contentType = "image/png";
        body = new byte[MediaService.MAX_BYTES + 1];
        assertThat(service.isReachable(token)).isFalse();
        body = new byte[]{1};
        assertThat(service.isReachable(token)).isTrue();
    }

    @Test
    void clipsOfTheSameSongShareTheDownload() {
        contentType = "audio/ogg";
        String url = "https://a.animethemes.moe/OP1.ogg";
        when(clipper.clip(any(), anyInt())).thenAnswer(i -> new byte[]{((Integer) i.getArgument(1)).byteValue()});
        UUID three = service.registerClip(url, 3);
        UUID eight = service.registerClip(url, 8);
        assertThat(service.load(three)).returns("audio/mpeg", Media::contentType);
        assertThat(service.load(three).bytes()).containsExactly(3);
        assertThat(service.load(eight).bytes()).containsExactly(8);
        assertThat(requests).isEqualTo(1);
        verify(clipper, times(2)).clip(any(), anyInt());
    }

    @Test
    void unknownTokenIsNotFound() {
        assertThatThrownBy(() -> service.load(UUID.randomUUID())).isInstanceOf(MediaNotFoundException.class);
    }

    @Test
    void voidsTheRoundAfterThreeSeparateFailuresAndCompensatesPlays() {
        UUID token = service.register(URL, MediaKind.IMAGE);
        String payload = GameJson.write(new CharactersEngine.Payload(List.of(new CharactersEngine.Item("A", List.of(), 1, token))));
        DailyChallenge challenge = challenge(GameType.CHARACTERS, TODAY, payload, "{\"items\":[]}");
        GamePlay play = new GamePlay(account(1, "a"), challenge, clock.now);
        play.saveState("{\"rounds\":[" + GameJson.write(RoundState.initial().close(400)) + "]}");
        play.addScore(400);
        play.advance();
        playRepository.save(play);

        status = HttpStatus.NOT_FOUND;
        for (int i = 0; i < 5; i++) fail(token);           // todas juntas: cuentan como una
        clock.now = clock.now.plusSeconds(301);
        fail(token);
        assertThat(rounds().get(0).isVoided()).isFalse();
        clock.now = clock.now.plusSeconds(301);
        fail(token);

        assertThat(rounds()).extracting(ChallengeRound::isVoided).containsExactly(true, false);
        assertThat(playRepository.findById(play.getId()).orElseThrow().getScore()).isEqualTo(2_500);
    }

    /** Un servidor saturado no debe regalar la ronda a todos. */
    @Test
    void localProblemsNeverVoidARound() {
        contentType = "audio/ogg";
        when(clipper.clip(any(), anyInt())).thenThrow(new MediaProcessingException("Demasiados recortes a la vez"));
        UUID token = service.registerClip("https://a.animethemes.moe/OP1.ogg", 3);
        challenge(GameType.CHARACTERS, TODAY, GameJson.write(new CharactersEngine.Payload(
                List.of(new CharactersEngine.Item("A", List.of(), 1, token)))));
        for (int i = 0; i < 4; i++) {
            fail(token);
            clock.now = clock.now.plusSeconds(301);
        }
        assertThat(rounds().get(0).isVoided()).isFalse();
    }

    /** Sin video se puede jugar con el audio; y calentar no espera a que se prepare. */
    @Test
    void videoProblemsNeverVoidARound() {
        String url = "https://v.animethemes.moe/OP1.webm";
        UUID token = service.register(url, MediaKind.BLURRED_VIDEO);
        when(videos.load(url, MediaKind.BLURRED_VIDEO)).thenThrow(new MediaProcessingException("todavía no"));
        challenge(GameType.CHARACTERS, TODAY, GameJson.write(new CharactersEngine.Payload(
                List.of(new CharactersEngine.Item("A", List.of(), 1, token)))));
        for (int i = 0; i < 4; i++) {
            fail(token);
            clock.now = clock.now.plusSeconds(301);
        }
        assertThat(rounds().get(0).isVoided()).isFalse();
        clearInvocations(videos);
        service.warm(List.of("{\"video\":\"" + token + "\"}"));
        verify(videos).prepare(url);
        verifyNoMoreInteractions(videos);
        assertThat(requests).isZero();
    }

    /** Hibernate no agrega columnas ni valores a una restricción que ya existe en producción. */
    @Test
    void theKindColumnHasNoListOfAllowedValues() {
        assertThat(jdbc.queryForList("select check_clause from information_schema.check_constraints", String.class))
                .noneMatch(clause -> clause.contains("AUDIO"));
    }

    @Test
    void warmedFilesSurviveAnOutage() {
        UUID token = service.register(URL, MediaKind.IMAGE);
        service.warm(List.of("{\"animeId\":1}", "{\"media\":\"" + token + "\"}"));
        status = HttpStatus.SERVICE_UNAVAILABLE;
        assertThat(service.load(token).bytes()).containsExactly(1, 2, 3);
    }

    private void fail(UUID token) {
        assertThatThrownBy(() -> service.load(token)).isInstanceOf(MediaUnavailableException.class);
    }

    private List<ChallengeRound> rounds() {
        return challengeRepository.findByGameTypeAndDay(GameType.CHARACTERS, TODAY).orElseThrow().getRounds();
    }

    @Test
    void preparesSeveralClipsAtOnce() {
        contentType = "audio/ogg";
        var together = new java.util.concurrent.CountDownLatch(2);
        var done = new java.util.concurrent.CountDownLatch(2);
        when(clipper.clip(any(), anyInt())).thenAnswer(i -> {
            together.countDown();
            if (together.await(5, java.util.concurrent.TimeUnit.SECONDS)) done.countDown();
            return new byte[]{1};
        });
        service.prepare(List.of(service.sharedClip("https://a.animethemes.moe/p1.ogg", 40), service.sharedClip("https://a.animethemes.moe/p2.ogg", 40)));
        assertThat(org.assertj.core.api.Assertions.catchThrowable(() -> assertThat(done.await(8, java.util.concurrent.TimeUnit.SECONDS)).isTrue())).isNull();
    }
}
