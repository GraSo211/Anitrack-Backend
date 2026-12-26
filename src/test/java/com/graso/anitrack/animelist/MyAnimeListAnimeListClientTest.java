package com.graso.anitrack.animelist;

import com.graso.anitrack.animelist.client.myanimelist.MyAnimeListAnimeListClient;
import com.graso.anitrack.animelist.client.myanimelist.mapper.MyAnimeListAnimeListMapper;
import com.graso.anitrack.animelist.client.myanimelist.mapper.MyAnimeListStatusMapper;
import com.graso.anitrack.animelist.model.AnimeStatus;
import com.graso.anitrack.animelist.model.ListStatusUpdate;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.web.reactive.function.client.ClientRequest;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import reactor.core.publisher.Mono;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.*;

class MyAnimeListAnimeListClientTest {

    private ClientRequest sent;

    private MyAnimeListAnimeListClient answering(HttpStatus status, String json) {
        WebClient web = WebClient.builder().baseUrl("https://mal.test").exchangeFunction(request -> {
            sent = request;
            return Mono.just(ClientResponse.create(status).header(HttpHeaders.CONTENT_TYPE, "application/json").body(json).build());
        }).build();
        return new MyAnimeListAnimeListClient(web, new MyAnimeListAnimeListMapper(), new MyAnimeListStatusMapper());
    }

    @Test
    void formOnlyHasProvidedFields() {
        assertThat(MyAnimeListAnimeListClient.toForm(new ListStatusUpdate(null, 8, null, null, null, null, null, null)))
                .isEqualTo(Map.of("score", List.of("8")));
    }

    @Test
    void formMapsMalNames() {
        assertThat(MyAnimeListAnimeListClient.toForm(new ListStatusUpdate("completed", 9, 12, true, 1, "nota", "2026-12-01", "")))
                .isEqualTo(Map.of("status", List.of("completed"), "score", List.of("9"),
                        "num_watched_episodes", List.of("12"), "is_rewatching", List.of("true"),
                        "num_times_rewatched", List.of("1"), "comments", List.of("nota"),
                        "start_date", List.of("2026-12-01"), "finish_date", List.of("")));
    }

    @Test
    void emptyCommentsAreSent() {
        assertThat(MyAnimeListAnimeListClient.toForm(new ListStatusUpdate(null, null, null, null, null, "", null, null)))
                .isEqualTo(Map.of("comments", List.of("")));
    }

    @Test
    void statusAsksForDetails() {
        var client = answering(HttpStatus.OK, """
                {"id":5,"title":"X","my_list_status":{"status":"completed","score":9,"num_episodes_watched":12,
                 "is_rewatching":false,"num_times_rewatched":2,"comments":"nota",
                 "start_date":"2026-12-01","finish_date":"2026-12"}}""");

        assertThat(client.getAnimeStatus("t", 5)).isEqualTo(new AnimeStatus("completed", 9, 12, false, 2, "nota", "2026-12-01", "2026-12"));
        assertThat(sent.url().getPath()).isEqualTo("/v2/anime/5");
        assertThat(sent.url().getQuery()).isEqualTo("fields=my_list_status{num_times_rewatched,comments,start_date,finish_date}");
    }

    @Test
    void updateReadsRewatchCountFromTheAnswer() {
        var client = answering(HttpStatus.OK, """
                {"status":"completed","score":9,"num_episodes_watched":12,"is_rewatching":false,"num_times_rewatched":3}""");

        assertThat(client.updateListStatus("t", 5, new ListStatusUpdate(null, 9, null, null, null, null, null, null)))
                .isEqualTo(new AnimeStatus("completed", 9, 12, false, 3, "", null, null));
        assertThat(sent.method()).isEqualTo(HttpMethod.PATCH);
    }

    @Test
    void deleteTreats404AsDone() {
        var missing = answering(HttpStatus.NOT_FOUND, "{}");
        assertThatCode(() -> missing.deleteFromList("t", 5)).doesNotThrowAnyException();
        assertThat(sent.method()).isEqualTo(HttpMethod.DELETE);
        assertThat(sent.url().getPath()).isEqualTo("/v2/anime/5/my_list_status");
        assertThat(sent.headers().getFirst(HttpHeaders.AUTHORIZATION)).isEqualTo("Bearer t");

        var broken = answering(HttpStatus.INTERNAL_SERVER_ERROR, "{}");
        assertThatThrownBy(() -> broken.deleteFromList("t", 5)).isInstanceOf(WebClientResponseException.class);
    }

    @Test
    void deleteAcceptsAnArrayBody() {
        assertThatCode(() -> answering(HttpStatus.OK, "[]").deleteFromList("t", 5)).doesNotThrowAnyException();
    }

    @Test
    void listReadsUpdatedAt() {
        var client = answering(HttpStatus.OK, """
                {"data":[{"node":{"id":5,"title":"X"},"list_status":{"status":"watching","score":0,
                 "num_episodes_watched":3,"is_rewatching":false,"updated_at":"2026-12-01T10:00:00+00:00"}}],"paging":{}}""");

        assertThat(client.getAnimeList("t", null).animeList().getFirst().updatedAt()).isEqualTo("2026-12-01T10:00:00+00:00");
    }
}
