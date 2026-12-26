package com.graso.anitrack.recommendation.client;

import com.graso.anitrack.anime.client.anilist.AniListClient;
import com.graso.anitrack.anime.client.anilist.mapper.AniListAnimeMapper;
import com.graso.anitrack.config.CacheConfiguration;
import com.graso.anitrack.config.WebClientConfiguration;
import com.graso.anitrack.recommendation.model.SeedMedia;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import reactor.core.publisher.Mono;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Petición a AniList: decodificación real de WebClient, filtrado y caché. */
class RecommendationsAniListTest {

    private final AtomicInteger requests = new AtomicInteger();

    private AnnotationConfigApplicationContext context(HttpStatus status, String body) {
        WebClient webClient = WebClient.builder()
                .exchangeFunction(request -> {
                    requests.incrementAndGet();
                    return Mono.just(ClientResponse.create(status)
                            .header("Content-Type", MediaType.APPLICATION_JSON_VALUE)
                            .body(body)
                            .build());
                })
                .build();
        var context = new AnnotationConfigApplicationContext();
        context.register(CacheConfiguration.class);
        context.registerBean(AniListClient.class, () -> new AniListClient(webClient, new AniListAnimeMapper(), com.graso.anitrack.anime.client.anilist.AniListResponseCache.disabled()));
        context.refresh();
        return context;
    }

    private static String sample() throws IOException {
        return new ClassPathResource("anilist/recommendations.json").getContentAsString(StandardCharsets.UTF_8);
    }

    @Test
    void mapsAndFiltersRecommendations() throws IOException {
        try (var context = context(HttpStatus.OK, sample())) {
            List<SeedMedia> result = context.getBean(AniListClient.class).findRecommendationsByMalIds(List.of(1));

            assertThat(result).hasSize(1);
            assertThat(result.get(0).idMal()).isEqualTo(1);
            assertThat(result.get(0).genres()).containsExactly("Action", "Sci-Fi");
            assertThat(result.get(0).recommendations()).extracting(r -> r.anime().id()).containsExactly(205, 6);
            assertThat(result.get(0).recommendations().get(0).rating()).isEqualTo(1674);
            assertThat(result.get(0).recommendations().get(0).anime().title().romaji()).isEqualTo("Samurai Champloo");
            assertThat(result.get(0).recommendations().get(0).prequelMalIds()).containsExactly(77);
            assertThat(result.get(0).recommendations().get(1).prequelMalIds()).isEmpty();
            assertThat(result.get(0).recommendations().get(1).anime().idMal()).isNull();
            assertThat(result.get(0).recommendations().get(1).anime().genres()).isEmpty();
        }
    }

    @Test
    void configuredWebClientAcceptsResponsesOver256Kb() throws IOException {
        byte[] body = ("{\"data\":{\"Page\":{\"media\":[{\"idMal\":1,\"genres\":[\"" + "x".repeat(400_000)
                + "\"]}]}}}").getBytes(StandardCharsets.UTF_8);
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            exchange.getRequestBody().readAllBytes();
            exchange.getResponseHeaders().add("Content-Type", MediaType.APPLICATION_JSON_VALUE);
            exchange.sendResponseHeaders(200, body.length);
            try (var out = exchange.getResponseBody()) {
                out.write(body);
            }
        });
        server.start();
        try {
            WebClient webClient = new WebClientConfiguration().aniListWebClient().mutate()
                    .baseUrl("http://127.0.0.1:" + server.getAddress().getPort())
                    .build();
            AniListClient client = new AniListClient(webClient, new AniListAnimeMapper(), com.graso.anitrack.anime.client.anilist.AniListResponseCache.disabled());

            assertThat(client.findRecommendationsByMalIds(List.of(1))).hasSize(1);
        } finally {
            server.stop(0);
        }
    }

    @Test
    void cachesByIdsRegardlessOfOrder() throws IOException {
        try (var context = context(HttpStatus.OK, sample())) {
            AniListClient client = context.getBean(AniListClient.class);
            client.findRecommendationsByMalIds(List.of(1, 2));
            client.findRecommendationsByMalIds(List.of(2, 1));
            assertThat(requests).hasValue(1);

            client.findRecommendationsByMalIds(List.of(1, 3));
            assertThat(requests).hasValue(2);
        }
    }

    @Test
    void doesNotCacheEmptyResults() {
        try (var context = context(HttpStatus.OK, "{\"data\":{\"Page\":{\"media\":[]}}}")) {
            AniListClient client = context.getBean(AniListClient.class);
            client.findRecommendationsByMalIds(List.of(1));
            client.findRecommendationsByMalIds(List.of(1));
            assertThat(requests).hasValue(2);
        }
    }

    @Test
    void propagatesAniListErrors() {
        try (var context = context(HttpStatus.TOO_MANY_REQUESTS, "{}")) {
            assertThatThrownBy(() -> context.getBean(AniListClient.class).findRecommendationsByMalIds(List.of(1)))
                    .isInstanceOf(WebClientResponseException.class);
        }
    }
}
