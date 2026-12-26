package com.graso.anitrack.anime.client.anilist;

import com.graso.anitrack.game.GameIntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import java.time.Clock;
import java.time.Duration;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AniListResponseCacheTest extends GameIntegrationTest {

    private static final Duration HOUR = Duration.ofHours(1);

    @Autowired AniListResponseRepository repository;
    private AniListResponseCache cache;
    private int requests;
    private String answer;

    @BeforeEach
    void setUp() {
        repository.deleteAll();
        cache = new AniListResponseCache(repository, clock);
        answer = "{\"data\":1}";
    }

    /** {@code answer == null}: AniList rechaza la consulta. */
    private final Supplier<String> aniList = () -> {
        requests++;
        if (answer == null) {
            throw WebClientResponseException.create(429, "Too Many Requests", null, null, null);
        }
        return answer;
    };

    @Test
    void asksOnceWhileFreshEvenAfterARestart() {
        assertThat(cache.get("k", HOUR, aniList)).isEqualTo("{\"data\":1}");
        cache = new AniListResponseCache(repository, clock);
        assertThat(cache.get("k", HOUR, aniList)).isEqualTo("{\"data\":1}");
        assertThat(requests).isEqualTo(1);

        clock.now = clock.now.plusSeconds(3601);
        answer = "{\"data\":2}";
        assertThat(cache.get("k", HOUR, aniList)).isEqualTo("{\"data\":2}");
    }

    @Test
    void servesTheLastAnswerWhenAniListRefuses() {
        cache.get("k", HOUR, aniList);
        clock.now = clock.now.plusSeconds(7200);
        answer = null;
        assertThat(cache.get("k", HOUR, aniList)).isEqualTo("{\"data\":1}");
        // y durante un minuto ni pregunta: insistir alarga el bloqueo
        assertThat(cache.get("k", HOUR, aniList)).isEqualTo("{\"data\":1}");
        assertThat(requests).isEqualTo(2);
    }

    @Test
    void whatCouldNotBeAnsweredIsRetriedInTheBackground() {
        answer = null;
        assertThatThrownBy(() -> cache.get("k", HOUR, aniList)).isInstanceOf(WebClientResponseException.class);
        answer = "{\"data\":3}";
        clock.now = clock.now.plusSeconds(61);
        cache.fillMissing();
        answer = null;
        assertThat(cache.get("k", HOUR, aniList)).isEqualTo("{\"data\":3}");
    }

    @Test
    void errorsAreNotRemembered() {
        answer = "{\"errors\":[{\"message\":\"x\"}],\"data\":null}";
        cache.get("k", HOUR, aniList);
        assertThat(repository.count()).isZero();
        assertThatThrownBy(() -> cache.get("otra", HOUR, () -> {
            throw WebClientResponseException.create(404, "Not Found", null, null, null);
        })).isInstanceOf(WebClientResponseException.class);
        cache.fillMissing();
    }

    @Test
    void oldAnswersAreDeleted() {
        cache.get("k", HOUR, aniList);
        clock.now = clock.now.plus(Duration.ofDays(31));
        cache.deleteOld();
        assertThat(repository.count()).isZero();
    }
}
