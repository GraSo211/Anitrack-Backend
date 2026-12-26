package com.graso.anitrack.recap;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.graso.anitrack.publiclist.PublicDataException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/** Lee la lista con la sesión de su dueño: el recap también funciona con listas privadas. */
@Component
@Slf4j
public class RecapListClient {

    private static final int PAGE_SIZE = 1000;
    private static final int MAX_PAGES = 20;
    private static final String FIELDS = "list_status,genres,studios,num_episodes,average_episode_duration,nsfw,mean,start_season";

    private final WebClient myAnimeList;

    public RecapListClient(WebClient myAnimeListWebClientSecondVersion) {
        this.myAnimeList = myAnimeListWebClientSecondVersion;
    }

    public List<RecapEntry> read(String token) {
        List<RecapEntry> list = new ArrayList<>();
        for (int page = 0; page < MAX_PAGES; page++) {
            Page answer = fetch(token, page * PAGE_SIZE);
            answer.data().stream().filter(entry -> entry.listStatus() != null).map(Page.Entry::toModel).forEach(list::add);
            if (answer.paging() == null || answer.paging().next() == null) break;
        }
        return list;
    }

    private Page fetch(String token, int offset) {
        try {
            Page page = myAnimeList.get()
                    .uri("/v2/users/@me/animelist?limit=" + PAGE_SIZE + "&offset=" + offset + "&nsfw=true&fields=" + FIELDS)
                    .headers(headers -> headers.setBearerAuth(token))
                    .retrieve()
                    .bodyToMono(Page.class)
                    .block(Duration.ofSeconds(10));
            if (page != null && page.data() != null) return page;
        } catch (WebClientResponseException.Unauthorized e) {
            throw new PublicDataException(HttpStatus.UNAUTHORIZED, "La sesión venció");
        } catch (RuntimeException e) {
            log.warn("No se pudo leer la lista para el recap: {}", e.toString());
        }
        throw new PublicDataException(HttpStatus.SERVICE_UNAVAILABLE, "MyAnimeList no responde");
    }

    private static int orZero(Integer value) {
        return value == null ? 0 : value;
    }

    private static List<String> names(List<Named> items) {
        return items == null ? List.of() : items.stream().map(Named::name).toList();
    }

    record Named(String name) {
    }

    record Page(List<Entry> data, Paging paging) {
        record Paging(String next) {
        }

        record Entry(Node node, @JsonProperty("list_status") ListStatus listStatus) {
            RecapEntry toModel() {
                return new RecapEntry(node.id(), node.title(),
                        node.picture() == null ? null
                                : node.picture().large() != null ? node.picture().large() : node.picture().medium(),
                        names(node.genres()), names(node.studios()),
                        orZero(node.episodes()), orZero(node.duration()), "black".equals(node.nsfw()),
                        listStatus.status(), orZero(listStatus.score()), node.mean() == null ? 0 : node.mean(),
                        node.season() == null ? 0 : orZero(node.season().year()),
                        orZero(listStatus.episodesWatched()), listStatus.finishDate(), listStatus.updatedAt());
            }
        }

        record Node(int id, String title, @JsonProperty("main_picture") Picture picture, List<Named> genres,
                    List<Named> studios, @JsonProperty("num_episodes") Integer episodes,
                    @JsonProperty("average_episode_duration") Integer duration, String nsfw, Double mean,
                    @JsonProperty("start_season") Season season) {
        }

        record Picture(String medium, String large) {
        }

        record Season(Integer year) {
        }

        record ListStatus(String status, Integer score, @JsonProperty("num_episodes_watched") Integer episodesWatched,
                          @JsonProperty("finish_date") String finishDate, @JsonProperty("updated_at") String updatedAt) {
        }
    }
}
