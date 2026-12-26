package com.graso.anitrack.calendar;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import java.time.Duration;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/** Lee listas públicas de MyAnimeList: un calendario suscripto no tiene la sesión de nadie. */
@Component
@Slf4j
public class PublicListClient {

    private final WebClient myAnimeList;
    private final String clientId;

    public PublicListClient(WebClient myAnimeListWebClientSecondVersion, @Value("${mal.client-id}") String clientId) {
        this.myAnimeList = myAnimeListWebClientSecondVersion;
        this.clientId = clientId;
    }

    @Cacheable("publicWatchingCache")
    public Set<Integer> findWatchingIds(String username) {
        try {
            Page page = myAnimeList.get()
                    .uri("/v2/users/{username}/animelist?status=watching&limit=1000&nsfw=true", username)
                    .header("X-MAL-CLIENT-ID", clientId)
                    .retrieve()
                    .bodyToMono(Page.class)
                    .block(Duration.ofSeconds(10));
            if (page == null || page.data() == null) throw unavailable();
            return page.data().stream().map(entry -> entry.node().id()).collect(Collectors.toSet());
        } catch (WebClientResponseException.NotFound e) {
            throw new CalendarException(HttpStatus.NOT_FOUND, "No existe ese usuario en MyAnimeList");
        } catch (WebClientResponseException.Forbidden e) {
            throw new CalendarException(HttpStatus.FORBIDDEN, "La lista de MyAnimeList es privada");
        } catch (CalendarException e) {
            throw e;
        } catch (RuntimeException e) {
            log.warn("No se pudo leer una lista pública de MyAnimeList: {}", e.toString());
            throw unavailable();
        }
    }

    private static CalendarException unavailable() {
        return new CalendarException(HttpStatus.SERVICE_UNAVAILABLE, "MyAnimeList no responde");
    }

    record Page(List<Entry> data) {
        record Entry(Node node) {
        }

        record Node(int id) {
        }
    }
}
