package com.graso.anitrack.calendar;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.web.reactive.function.client.ClientRequest;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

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
                .isInstanceOfSatisfying(CalendarException.class,
                        e -> assertThat(e.getStatus().value()).isEqualTo(expected));
    }

    @Test
    void aTimeoutIsUnavailable() {
        var client = new PublicListClient(WebClient.builder().baseUrl("https://mal.test")
                .exchangeFunction(request -> Mono.error(new TimeoutException())).build(), "app-id");

        assertThatThrownBy(() -> client.findWatchingIds("graso"))
                .isInstanceOfSatisfying(CalendarException.class,
                        e -> assertThat(e.getStatus()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE));
    }
}
