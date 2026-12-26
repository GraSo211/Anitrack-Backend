package com.graso.anitrack.publiclist;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/** Lee listas públicas de MyAnimeList: ni un calendario suscripto ni un visitante tienen la sesión del dueño. */
@Component
@Slf4j
public class PublicListClient {

    private static final int PAGE_SIZE = 1000;
    private static final int MAX_PAGES = 20;

    private final WebClient myAnimeList;
    private final String clientId;

    public PublicListClient(WebClient myAnimeListWebClientSecondVersion, @Value("${mal.client-id}") String clientId) {
        this.myAnimeList = myAnimeListWebClientSecondVersion;
        this.clientId = clientId;
    }

    @Cacheable("publicWatchingCache")
    public Set<Integer> findWatchingIds(String username) {
        return fetch("/v2/users/{username}/animelist?status=watching&limit=1000&nsfw=true", username)
                .data().stream().map(entry -> entry.node().id()).collect(Collectors.toSet());
    }

    public List<PublicListEntry> readList(String username) {
        List<PublicListEntry> list = new ArrayList<>();
        for (int page = 0; page < MAX_PAGES; page++) {
            Page answer = fetch("/v2/users/{username}/animelist?limit=" + PAGE_SIZE + "&offset=" + page * PAGE_SIZE
                    + "&nsfw=true&fields=list_status,genres,num_episodes,average_episode_duration,nsfw", username);
            answer.data().stream().filter(entry -> entry.listStatus() != null).map(Page.Entry::toModel).forEach(list::add);
            if (answer.paging() == null || answer.paging().next() == null) break;
        }
        return list;
    }

    private Page fetch(String uri, String username) {
        try {
            Page page = myAnimeList.get()
                    .uri(uri, username)
                    .header("X-MAL-CLIENT-ID", clientId)
                    .retrieve()
                    .bodyToMono(Page.class)
                    .block(Duration.ofSeconds(10));
            if (page == null || page.data() == null) throw unavailable();
            return page;
        } catch (WebClientResponseException.NotFound e) {
            throw new PublicDataException(HttpStatus.NOT_FOUND, "No existe ese usuario en MyAnimeList");
        } catch (WebClientResponseException.Forbidden e) {
            throw new PublicDataException(HttpStatus.FORBIDDEN, "La lista de MyAnimeList es privada");
        } catch (PublicDataException e) {
            throw e;
        } catch (RuntimeException e) {
            log.warn("No se pudo leer una lista pública de MyAnimeList: {}", e.toString());
            throw unavailable();
        }
    }

    private static PublicDataException unavailable() {
        return new PublicDataException(HttpStatus.SERVICE_UNAVAILABLE, "MyAnimeList no responde");
    }

    private static int orZero(Integer value) {
        return value == null ? 0 : value;
    }

    record Page(List<Entry> data, Paging paging) {
        record Paging(String next) {
        }

        record Entry(Node node, @JsonProperty("list_status") ListStatus listStatus) {
            PublicListEntry toModel() {
                return new PublicListEntry(
                        node.id(),
                        node.title(),
                        node.picture() == null ? null
                                : node.picture().large() != null ? node.picture().large() : node.picture().medium(),
                        node.genres() == null ? List.of() : node.genres().stream().map(Genre::name).toList(),
                        orZero(node.episodes()), orZero(node.duration()), "black".equals(node.nsfw()),
                        listStatus.status(), orZero(listStatus.score()), orZero(listStatus.episodesWatched()), listStatus.updatedAt());
            }
        }

        record Node(int id, String title, @JsonProperty("main_picture") Picture picture, List<Genre> genres,
                    @JsonProperty("num_episodes") Integer episodes,
                    @JsonProperty("average_episode_duration") Integer duration, String nsfw) {
        }

        record Picture(String medium, String large) {
        }

        record Genre(String name) {
        }

        record ListStatus(String status, Integer score, @JsonProperty("num_episodes_watched") Integer episodesWatched,
                          @JsonProperty("updated_at") String updatedAt) {
        }
    }
}
