package com.graso.anitrack.anime.client.anilist;

import com.graso.anitrack.anime.client.anilist.mapper.AniListAnimeMapper;
import com.graso.anitrack.game.GameIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/** Cada listado del sitio sigue andando con AniList caído si alguna vez respondió. */
class AniListClientStoredAnswersTest extends GameIntegrationTest {

    @Autowired AniListResponseRepository repository;

    @Test
    void everyListIsAskedOnceAndDifferentQueriesAreNotMixed() {
        repository.deleteAll();
        AtomicInteger requests = new AtomicInteger();
        WebClient web = WebClient.builder().exchangeFunction(request -> {
            requests.incrementAndGet();
            return Mono.just(ClientResponse.create(HttpStatus.OK).header("Content-Type", "application/json")
                    .body("{\"data\":{\"Page\":{\"pageInfo\":{\"hasNextPage\":false},\"media\":[],\"airingSchedules\":[]}}}").build());
        }).build();
        AniListClient client = new AniListClient(web, new AniListAnimeMapper(), new AniListResponseCache(repository, clock));
        List<Runnable> lists = List.of(
                () -> client.findUpcomingAnimeReleases(5), () -> client.findUpcomingAnimeReleases(6),
                () -> client.findSeasonTrendAnimes(5), () -> client.findMostValoratedAnimes(5), () -> client.findMostPopularAnimes(5),
                () -> client.findAnimesByFilters(5, 1, "clannad", null, null, 0, null, null),
                () -> client.findAnimesByFilters(5, 1, "naruto", null, null, 0, null, null));

        lists.forEach(Runnable::run);
        int first = requests.get();
        lists.forEach(Runnable::run);

        assertThat(first).isGreaterThanOrEqualTo(lists.size());
        assertThat(requests.get()).isEqualTo(first);
        assertThat(repository.count()).isEqualTo(first);
    }
}
