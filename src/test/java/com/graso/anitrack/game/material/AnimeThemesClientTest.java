package com.graso.anitrack.game.material;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AnimeThemesClientTest {

    private static AnimeThemesClient answering(String json) {
        return new AnimeThemesClient(WebClient.builder().baseUrl("https://themes.test").exchangeFunction(request ->
                Mono.just(ClientResponse.create(HttpStatus.OK).header(HttpHeaders.CONTENT_TYPE, "application/json").body(json).build())).build());
    }

    private static String anime(String type, String song) {
        return """
                [{"animethemes":[{"type":"%s","sequence":1,"song":{"title":{"romaji":"%s"},"performances":[{"alias":"LiSA"}]},
                 "animethemeentries":[{"spoiler":false,"nsfw":false,"videos":{"nodes":[{"overlap":"NONE","link":null,"size":1,"resolution":720,"nc":true,"subbed":false,"lyrics":false,"audio":{"link":"https://a.animethemes.moe/%s.ogg","size":10}}]}}]}]}]"""
                .formatted(type, song, song);
    }

    @Test
    void findsTheOpeningOfEachAnimeInOneRequest() {
        var openings = answering("{\"data\":{\"a7\":" + anime("OP", "Uno") + ",\"a8\":" + anime("ED", "Dos") + ",\"a9\":[]}}")
                .findFirstOpenings(List.of(7, 8, 9), 100);

        assertThat(openings).containsOnlyKeys(7);
        assertThat(openings.get(7)).isEqualTo(new AnimeThemesClient.Opening("Uno", "LiSA", "https://a.animethemes.moe/Uno.ogg", null));
    }

    @Test
    void anAnswerWithoutDataIsAFailure() {
        assertThatThrownBy(() -> answering("{\"errors\":[{}]}").findFirstOpenings(List.of(7), 100)).isInstanceOf(IllegalStateException.class);
    }
}
