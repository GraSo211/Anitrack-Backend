package com.graso.anitrack.publiclist;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.web.reactive.function.client.ClientRequest;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeoutException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PublicListClientTest {

    private ClientRequest sent;

    private PublicListClient answering(int status, String json) {
        return new PublicListClient(WebClient.builder().baseUrl("https://mal.test").exchangeFunction(request -> {
            sent = request;
            return Mono.just(ClientResponse.create(HttpStatus.valueOf(status))
                    .header(HttpHeaders.CONTENT_TYPE, "application/json").body(json).build());
        }).build(), "app-id");
    }

    @Test
    void readsThePublicListWithOnlyTheAppId() {
        var client = answering(200, """
                {"data":[{"node":{"id":20,"title":"Naruto"}},{"node":{"id":21,"title":"One Piece"}}],"paging":{}}""");

        assertThat(client.findWatchingIds("graso")).isEqualTo(Set.of(20, 21));
        assertThat(sent.url().getPath()).isEqualTo("/v2/users/graso/animelist");
        assertThat(sent.url().getQuery()).isEqualTo("status=watching&limit=1000&nsfw=true");
        assertThat(sent.headers().getFirst("X-MAL-CLIENT-ID")).isEqualTo("app-id");
        assertThat(sent.headers().containsHeader(HttpHeaders.AUTHORIZATION)).isFalse();
    }

    @ParameterizedTest
    @CsvSource({"404,404", "403,403", "401,503", "429,503", "500,503"})
    void tellsApartMissingPrivateAndUnavailable(int fromMal, int expected) {
        assertThatThrownBy(() -> answering(fromMal, "{}").findWatchingIds("graso"))
                .isInstanceOfSatisfying(PublicDataException.class,
                        e -> assertThat(e.getStatus().value()).isEqualTo(expected));
    }

    @Test
    void aTimeoutIsUnavailable() {
        var client = new PublicListClient(WebClient.builder().baseUrl("https://mal.test")
                .exchangeFunction(request -> Mono.error(new TimeoutException())).build(), "app-id");

        assertThatThrownBy(() -> client.findWatchingIds("graso"))
                .isInstanceOfSatisfying(PublicDataException.class,
                        e -> assertThat(e.getStatus()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE));
    }

    @Test
    void readsTheWholeListPageByPage() {
        List<String> queries = new ArrayList<>();
        var client = new PublicListClient(WebClient.builder().baseUrl("https://mal.test").exchangeFunction(request -> {
            queries.add(request.url().getQuery());
            boolean first = queries.size() == 1;
            return Mono.just(ClientResponse.create(HttpStatus.OK).header(HttpHeaders.CONTENT_TYPE, "application/json").body("""
                    {"data":[{"node":{"id":%d,"title":"X","main_picture":{"medium":"m","large":"l"},"genres":[{"id":1,"name":"Action"}],
                     "num_episodes":12,"average_episode_duration":1440,"nsfw":"white"},
                     "list_status":{"status":"completed","score":9,"num_episodes_watched":12,"updated_at":"2026-01-01T00:00:00+00:00"}}],
                     "paging":{%s}}""".formatted(queries.size(), first ? "\"next\":\"https://otro.sitio/x\"" : "")).build());
        }).build(), "app-id");

        assertThat(client.readList("graso")).containsExactly(
                new PublicListEntry(1, "X", "l", List.of("Action"), 12, 1440, false, "completed", 9, 12, "2026-01-01T00:00:00+00:00"),
                new PublicListEntry(2, "X", "l", List.of("Action"), 12, 1440, false, "completed", 9, 12, "2026-01-01T00:00:00+00:00"));
        assertThat(queries.get(0)).contains("offset=0", "fields=list_status,genres,num_episodes,average_episode_duration,nsfw");
        assertThat(queries.get(1)).contains("offset=1000");
    }
}
