package com.graso.anitrack.anime;

import com.graso.anitrack.administrator.service.HiddenAiringAnimeService;
import com.graso.anitrack.anime.client.anilist.AniListClient;
import com.graso.anitrack.anime.client.anilist.mapper.AniListAnimeMapper;
import com.graso.anitrack.anime.controller.AnimeController;
import com.graso.anitrack.anime.service.AnimeService;
import com.graso.anitrack.config.CacheConfiguration;
import com.graso.anitrack.config.GlobalExceptionHandler;
import com.graso.anitrack.translation.service.DescriptionTranslationService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.validation.beanvalidation.MethodValidationPostProcessor;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static org.mockito.Mockito.mock;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** GET /api/v1/anime/{id}/similar, desde el controller hasta la respuesta de AniList. */
class SimilarAnimesTest {

    private final AtomicInteger requests = new AtomicInteger();
    private AnnotationConfigApplicationContext context;

    @AfterEach
    void close() {
        context.close();
    }

    private MockMvc mockMvc(HttpStatus status, String body) {
        WebClient webClient = WebClient.builder()
                .exchangeFunction(request -> {
                    requests.incrementAndGet();
                    return Mono.just(ClientResponse.create(status)
                            .header("Content-Type", MediaType.APPLICATION_JSON_VALUE)
                            .body(body)
                            .build());
                })
                .build();
        context = new AnnotationConfigApplicationContext();
        context.register(CacheConfiguration.class);
        context.registerBean(MethodValidationPostProcessor.class);
        context.registerBean(AniListClient.class, () -> new AniListClient(webClient, new AniListAnimeMapper(), com.graso.anitrack.anime.client.anilist.AniListResponseCache.disabled()));
        context.registerBean(AnimeService.class, () -> new AnimeService(
                context.getBean(AniListClient.class), mock(HiddenAiringAnimeService.class)));
        context.registerBean(AnimeController.class, () -> new AnimeController(
                context.getBean(AnimeService.class), mock(DescriptionTranslationService.class)));
        context.refresh();
        return MockMvcBuilders.standaloneSetup(context.getBean(AnimeController.class))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    private static String page(String... nodes) {
        return "{\"data\":{\"Media\":{\"recommendations\":{\"nodes\":[" + String.join(",", nodes) + "]}}}}";
    }

    private static String node(int id, int rating) {
        return node(id, rating, "ANIME", false, "");
    }

    private static String node(int id, int rating, String type, boolean adult, String prequelFormat) {
        String relations = prequelFormat.isEmpty() ? "null" : "{\"edges\":[{\"relationType\":\"PREQUEL\",\"node\":"
                + "{\"idMal\":1,\"type\":\"ANIME\",\"format\":\"" + prequelFormat
                + "\",\"startDate\":{\"year\":2010,\"month\":1,\"day\":1}}}]}";
        return "{\"rating\":" + rating + ",\"mediaRecommendation\":{\"id\":" + id + ",\"idMal\":" + id
                + ",\"type\":\"" + type + "\",\"isAdult\":" + adult
                + ",\"title\":{\"romaji\":\"T" + id + "\"},\"genres\":[\"Drama\"],\"averageScore\":80,"
                + "\"startDate\":{\"year\":2020,\"month\":1,\"day\":1},\"relations\":" + relations + "}}";
    }

    @Test
    void keepsAniListOrderAndMapsCards() throws Exception {
        mockMvc(HttpStatus.OK, page(node(30, 90), node(10, 50), node(20, 10)))
                .perform(get("/api/v1/anime/21355/similar"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].id").value(org.hamcrest.Matchers.contains(30, 10, 20)))
                .andExpect(jsonPath("$[0].idMal").value(30))
                .andExpect(jsonPath("$[0].title.romaji").value("T30"))
                .andExpect(jsonPath("$[0].genres[0]").value("Drama"))
                .andExpect(jsonPath("$[0].averageScore").value(80));
    }

    @Test
    void dropsSelfSequelsAndUnsafeNodesBeforeLimiting() throws Exception {
        mockMvc(HttpStatus.OK, page(
                node(21355, 100),
                node(2, 90, "ANIME", false, "TV"),
                node(3, 80, "MANGA", false, ""),
                node(4, 70, "ANIME", true, ""),
                node(5, 0),
                "{\"rating\":60,\"mediaRecommendation\":null}",
                node(6, 50, "ANIME", false, "OVA"),
                node(7, 40),
                node(8, 30)))
                .perform(get("/api/v1/anime/21355/similar").param("cant", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].id").value(org.hamcrest.Matchers.contains(6, 7)));
    }

    @Test
    void defaultsTo12AndCachesTheFullListById() throws Exception {
        MockMvc mockMvc = mockMvc(HttpStatus.OK, page(IntStream.rangeClosed(1, 25)
                .mapToObj(i -> node(i, 100 - i))
                .collect(Collectors.joining(","))));

        mockMvc.perform(get("/api/v1/anime/21355/similar")).andExpect(jsonPath("$.length()").value(12));
        mockMvc.perform(get("/api/v1/anime/21355/similar").param("cant", "24"))
                .andExpect(jsonPath("$.length()").value(24));

        assertThat(requests).hasValue(1);
    }

    @Test
    void rejectsCantOutOfRange() throws Exception {
        MockMvc mockMvc = mockMvc(HttpStatus.OK, page());

        mockMvc.perform(get("/api/v1/anime/1/similar").param("cant", "0")).andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/v1/anime/1/similar").param("cant", "25")).andExpect(status().isBadRequest());
        assertThat(requests).hasValue(0);
    }

    @Test
    void returnsEmptyListForMissingDataAndDoesNotCacheIt() throws Exception {
        for (String body : new String[]{
                page(),
                "{\"data\":{\"Media\":null}}",
                "{\"data\":{\"Media\":{\"recommendations\":null}}}",
                "{\"data\":{\"Media\":{\"recommendations\":{\"nodes\":null}}}}"}) {
            requests.set(0);
            MockMvc mockMvc = mockMvc(HttpStatus.OK, body);

            mockMvc.perform(get("/api/v1/anime/1/similar")).andExpect(status().isOk()).andExpect(content().json("[]"));
            mockMvc.perform(get("/api/v1/anime/1/similar")).andExpect(status().isOk());

            assertThat(requests).hasValue(2);
            context.close();
        }
    }

    @Test
    void unknownIdIs404() throws Exception {
        mockMvc(HttpStatus.NOT_FOUND, "{\"data\":{\"Media\":null}}")
                .perform(get("/api/v1/anime/999999/similar"))
                .andExpect(status().isNotFound());
    }
}
