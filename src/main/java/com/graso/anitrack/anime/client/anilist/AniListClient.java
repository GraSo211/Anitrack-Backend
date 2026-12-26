package com.graso.anitrack.anime.client.anilist;

import com.graso.anitrack.anime.client.anilist.dto.*;
import com.graso.anitrack.anime.client.anilist.mapper.AniListAnimeMapper;
import com.graso.anitrack.anime.model.*;
import com.graso.anitrack.recommendation.model.RecommendedAnime;
import com.graso.anitrack.recommendation.model.SeedMedia;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.*;
import java.util.function.Supplier;

@Component
@Slf4j
@RequiredArgsConstructor
public class AniListClient {
    private static final JsonMapper MAPPER = JsonMapper.builder().build();
    private static final int KIDS_TAG_MIN_RANK = 80;

    private final WebClient aniListWebClient;
    private final AniListAnimeMapper aniListAnimeMapper;
    private final AniListResponseCache responseCache;

    @Value("${anitrack.anilist.releasing.sleep-ms:2500}")
    private long releasingSleepMs;

    @Value("${anitrack.anilist.releasing.max-pages:100}")
    private int releasingMaxPages;

    @Value("${anitrack.anilist.releasing.retry-after-429-ms:60000}")
    private long retryAfter429Ms;

    @Value("${anitrack.anilist.releasing.max-retries-per-page:3}")
    private int maxRetriesPerPage;

    private <T> T executeQuery(String query, Map<String, Object> variables, Class<T> responseType) {
        return executeQuery(query, variables, variables, responseType);
    }

    /** @param identity lo que distingue a esta consulta de otras, si las variables cambian en cada llamada */
    private <T> T executeQuery(String query, Map<String, Object> variables, Map<String, Object> identity, Class<T> responseType) {
        // los horarios de emisión cambian seguido; el resto casi nunca
        Duration freshFor = query.contains("iring") ? Duration.ofHours(1) : Duration.ofHours(12);
        String json = responseCache.get(fingerprint(query, identity), freshFor, () -> aniListWebClient
                .post()
                .uri("")
                .bodyValue(new PostQueryDto(query, variables))
                .retrieve()
                .bodyToMono(String.class)
                .block(Duration.ofSeconds(10)));
        return json == null ? null : MAPPER.readValue(json, responseType);
    }

    private static String fingerprint(String query, Map<String, Object> identity) {
        try {
            byte[] text = (query + MAPPER.writeValueAsString(new TreeMap<>(identity == null ? Map.of() : identity))).getBytes(StandardCharsets.UTF_8);
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(text));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    static final String ANIME_MEDIA_FIELDS = """
            id
            idMal
            title {
              romaji
              english
            }
            status
            description(asHtml: true)
            startDate {
              year
              month
              day
            }
            endDate {
              year
              month
              day
            }
            season
            seasonYear
            episodes
            duration
            countryOfOrigin
            source
            trailer {
              id
              site
              thumbnail
            }
            coverImage {
              extraLarge
              large
              medium
              color
            }
            bannerImage
            genres
            synonyms
            averageScore
            popularity
            relations {
              edges {
                relationType
                node {
                  id
                  type
                  title {
                    romaji
                  }
                  coverImage {
                    extraLarge
                    large
                    medium
                    color
                  }
                }
              }
            }
            studios {
              edges {
                isMain
                node {
                  id
                  name
                }
              }
            }
            isAdult
            nextAiringEpisode {
              id
              airingAt
              timeUntilAiring
              episode
              mediaId
            }
            """;

    static final String ANIME_DETAIL_FIELDS = ANIME_MEDIA_FIELDS + """
            rankings {
              rank
              type
              format
              year
              season
              allTime
              context
            }
            tags {
              id
              name
              rank
              category
              isGeneralSpoiler
              isMediaSpoiler
            }
            externalLinks {
              id
              site
              url
              type
              icon
              color
              language
            }
            characters(page: 1, perPage: 6, sort: [ROLE, RELEVANCE, ID]) {
              pageInfo {
                total
                hasNextPage
              }
              edges {
                role
                node {
                  id
                  name {
                    full
                    native
                  }
                  image {
                    large
                    medium
                  }
                }
                voiceActors(language: JAPANESE, sort: [RELEVANCE, ID]) {
                  id
                  name {
                    full
                    native
                  }
                  image {
                    large
                    medium
                  }
                }
              }
            }
            staff(page: 1, perPage: 12, sort: [RELEVANCE, ID]) {
              pageInfo {
                total
                hasNextPage
              }
              edges {
                role
                node {
                  id
                  name {
                    full
                    native
                  }
                  image {
                    large
                    medium
                  }
                }
              }
            }
            """;

    static final String FETCH_ANIME_BY_ID_QUERY = """
            query($id: Int, $idMal: Int) {
              Media(id: $id, idMal: $idMal, type: ANIME) {
            """ + ANIME_DETAIL_FIELDS + """
              }
            }
            """;

    static final String FETCH_ANIMES_BY_MAL_IDS_QUERY = """
            query($idMal_in: [Int]) {
              Page(page: 1, perPage: 50) {
                media(idMal_in: $idMal_in, type: ANIME) {
            """ + ANIME_MEDIA_FIELDS + """
                  tags {
                    name
                    rank
                    category
                    isGeneralSpoiler
                    isMediaSpoiler
                  }
                }
              }
            }
            """;

    /** Campos de cada nodo de recommendations; los comparten las dos consultas que las piden. */
    static final String RECOMMENDATION_NODE_FIELDS = """
            rating
            mediaRecommendation {
              id
              idMal
              type
              isAdult
              title {
                romaji
                english
              }
              coverImage {
                extraLarge
                large
                medium
                color
              }
              format
              averageScore
              genres
              startDate {
                year
                month
                day
              }
              relations {
                edges {
                  relationType
                  node {
                    idMal
                    type
                    format
                    startDate {
                      year
                      month
                      day
                    }
                  }
                }
              }
            }
            """;

    static final String FETCH_RECOMMENDATIONS_BY_MAL_IDS_QUERY = """
            query($ids: [Int]) {
              Page(page: 1, perPage: 25) {
                media(idMal_in: $ids, type: ANIME) {
                  id
                  idMal
                  genres
                  recommendations(page: 1, perPage: 10, sort: [RATING_DESC]) {
                    nodes {
""" + RECOMMENDATION_NODE_FIELDS + """
                    }
                  }
                }
              }
            }
            """;

    static final String FETCH_SIMILAR_ANIMES_QUERY = """
            query($id: Int) {
              Media(id: $id, type: ANIME) {
                recommendations(page: 1, perPage: 25, sort: [RATING_DESC]) {
                  nodes {
            """ + RECOMMENDATION_NODE_FIELDS + """
                  }
                }
              }
            }
            """;

    static final String FETCH_CHARACTERS_PAGE_QUERY = """
            query($id: Int, $page: Int) {
              Media(id: $id, type: ANIME) {
                id
                characters(page: $page, perPage: 25, sort: [ROLE, RELEVANCE, ID]) {
                  pageInfo {
                    total
                    hasNextPage
                  }
                  edges {
                    role
                    node {
                      id
                      name {
                        full
                        native
                      }
                      image {
                        large
                        medium
                      }
                    }
                    voiceActors(language: JAPANESE, sort: [RELEVANCE, ID]) {
                      id
                      name {
                        full
                        native
                      }
                      image {
                        large
                        medium
                      }
                    }
                  }
                }
              }
            }
            """;

    static final String FETCH_STAFF_PAGE_QUERY = """
            query($id: Int, $page: Int) {
              Media(id: $id, type: ANIME) {
                id
                staff(page: $page, perPage: 25, sort: [RELEVANCE, ID]) {
                  pageInfo {
                    total
                    hasNextPage
                  }
                  edges {
                    role
                    node {
                      id
                      name {
                        full
                        native
                      }
                      image {
                        large
                        medium
                      }
                    }
                  }
                }
              }
            }
            """;

    public PageResult<AnimeCharacter> findCharacters(int id, int page) {
        ResponseFetchByIdAniListDto response = executeQuery(FETCH_CHARACTERS_PAGE_QUERY,
                Map.of("id", id, "page", page), ResponseFetchByIdAniListDto.class);
        if (response == null || response.data() == null || response.data().media() == null) {
            return new PageResult<>(List.of(), page, false, 0);
        }
        return aniListAnimeMapper.toCharacterPage(response.data().media().characters(), page);
    }

    public PageResult<StaffMember> findStaff(int id, int page) {
        ResponseFetchByIdAniListDto response = executeQuery(FETCH_STAFF_PAGE_QUERY,
                Map.of("id", id, "page", page), ResponseFetchByIdAniListDto.class);
        if (response == null || response.data() == null || response.data().media() == null) {
            return new PageResult<>(List.of(), page, false, 0);
        }
        return aniListAnimeMapper.toStaffPage(response.data().media().staff(), page);
    }

    public Anime findById(int id) {
        ResponseFetchByIdAniListDto response = executeQuery(FETCH_ANIME_BY_ID_QUERY, Map.of("id", id), ResponseFetchByIdAniListDto.class);
        return aniListAnimeMapper.toDomain(response);
    }

    public Anime findByMalId(int id) {
        ResponseFetchByIdAniListDto response = executeQuery(FETCH_ANIME_BY_ID_QUERY, Map.of("idMal", id), ResponseFetchByIdAniListDto.class);
        return aniListAnimeMapper.toDomain(response);
    }

    public List<Anime> findByMalIds(List<Integer> ids) {
        if (ids == null || ids.isEmpty()) return List.of();
        ResponseBatchAniListDto response = executeQuery(
                FETCH_ANIMES_BY_MAL_IDS_QUERY,
                Map.of("idMal_in", ids),
                ResponseBatchAniListDto.class
        );
        if (response == null || response.data() == null || response.data().page() == null
                || response.data().page().media() == null) {
            return List.of();
        }
        return response.data().page().media().stream()
                .map(aniListAnimeMapper::toDomain)
                .toList();
    }

    /** La clave va ordenada: las mismas semillas en otro orden reutilizan la entrada. */
    @Cacheable(value = "recommendationsCache", key = "#malIds.stream().sorted().toList()",
            unless = "#result == null or #result.isEmpty()")
    public List<SeedMedia> findRecommendationsByMalIds(List<Integer> malIds) {
        ResponseRecommendationsAniListDto response = executeQuery(
                FETCH_RECOMMENDATIONS_BY_MAL_IDS_QUERY,
                Map.of("ids", malIds),
                ResponseRecommendationsAniListDto.class
        );
        if (response == null || response.data() == null || response.data().page() == null
                || response.data().page().media() == null) {
            return List.of();
        }
        return response.data().page().media().stream()
                .map(aniListAnimeMapper::toSeedMedia)
                .toList();
    }

    /**
     * Similares a un anime (id de AniList), en el orden de AniList y sin secuelas: al no haber lista
     * de usuario, cualquier precuela relevante descarta al candidato.
     */
    @Cacheable(value = "similarAnimesCache", key = "#id", unless = "#result == null or #result.isEmpty()")
    public List<AnimeCard> findSimilarAnimes(int id) {
        ResponseSimilarAniListDto response = executeQuery(
                FETCH_SIMILAR_ANIMES_QUERY, Map.of("id", id), ResponseSimilarAniListDto.class);
        if (response == null || response.data() == null || response.data().media() == null) {
            return List.of();
        }
        return aniListAnimeMapper.toRecommendedAnimes(response.data().media().recommendations()).stream()
                .filter(recommended -> recommended.prequelMalIds().isEmpty())
                .map(RecommendedAnime::anime)
                .filter(anime -> anime.id() != id)
                .toList();
    }

    @Cacheable(value = "bannerImageCache", unless = "#result == null")
    public Map<String, String> fetchBannerImage() {
        final String currentSeason = MediaSeason.current().toString();
        final int currentYear = LocalDate.now().getYear();
        final String query = String.format("""
                query{
                    Page(perPage: 10) {
                        media(
                        type: ANIME
                        season: %s
                        seasonYear: %d
                        sort: POPULARITY_DESC
                        ) {
                        bannerImage
                        }
                    }
                }
                """, currentSeason, currentYear);
        ResponseBannerImageAniListDto response = executeQuery(query, null, ResponseBannerImageAniListDto.class);
        if (response == null || response.data() == null || response.data().page() == null) {
            return null;
        }

        String imageLink = response
                .data()
                .page()
                .media()
                .stream()
                .map(ResponseBannerImageAniListDto.Data.Page.Media::bannerImage)
                .filter(Objects::nonNull)
                .findFirst()
                .orElse(null);

        return imageLink != null ? Map.of("link", imageLink) : null;
    }

    public List<AnimeTopSeason> findTopSeasonAnime() {
        String actualSeason = MediaSeason.current().toString();
        int actualYear = LocalDate.now().getYear();
        final String query = String.format("""
                   query{
                        topScored: Page(perPage: 5) {
                            media(
                            season: %s
                            seasonYear: %d
                            type: ANIME
                            sort: SCORE_DESC
                            ) {
                            id
                            title {
                                romaji
                                english
                            }
                            bannerImage
                            meanScore
                            popularity
                            }
                        }
                
                        topPopular: Page(perPage: 5) {
                            media(
                            season: %s
                            seasonYear: %d
                            type: ANIME
                            sort: POPULARITY_DESC
                            ) {
                            id
                            title {
                                romaji
                                english
                            }
                            bannerImage
                            meanScore
                            popularity
                            }
                        }
                
                    }
                """, actualSeason, actualYear, actualSeason, actualYear
        );
        ResponseTopSeasonAnimeDto response = executeQuery(query, null, ResponseTopSeasonAnimeDto.class);

        if (response == null || response.data() == null) {
            return List.of();
        }

        List<AnimeTopSeason> candidates = new ArrayList<>();
        ResponseTopSeasonAnimeDto.Data.AnimeData topScored = response.data().topScored();
        ResponseTopSeasonAnimeDto.Data.AnimeData topPopular = response.data().topPopular();

        if (topScored != null && topScored.media() != null) {
            topScored.media().stream()
                    .map(aniListAnimeMapper::toAnimeTopSeason)
                    .forEach(candidates::add);
        }
        if (topPopular != null && topPopular.media() != null) {
            topPopular.media().stream()
                    .map(aniListAnimeMapper::toAnimeTopSeason)
                    .forEach(candidates::add);
        }
        return candidates;
    }

    @Cacheable(value = "releasingAnimesCache", unless = "#result == null || #result.isEmpty()")
    public List<AnimeReleasing> findReleasingAnimes() {
        final String query = """
                        query ($page: Int, $perPage: Int, $from: Int, $to: Int) {
                          Page(page: $page, perPage: $perPage) {
                            pageInfo {
                              currentPage
                              hasNextPage
                            }
                            airingSchedules(airingAt_greater: $from, airingAt_lesser: $to, sort: TIME) {
                              id
                              airingAt
                              timeUntilAiring
                              episode
                              mediaId
                              media {
                                id
                                idMal
                                isAdult
                                tags {
                                  name
                                  rank
                                }
                                title {
                                  romaji
                                  english
                                }
                                coverImage {
                                  extraLarge
                                  large
                                  medium
                                  color
                                }
                              }
                            }
                          }
                        }
                """;
        long now = Instant.now().getEpochSecond();
        long from = now;
        long to = now + Duration.ofDays(7).getSeconds();

        Map<Integer, AnimeReleasing> byMedia = new LinkedHashMap<>();
        int nPage = 1;
        boolean hasNextPage;
        do {
            if (nPage > 1) {
                sleepBetweenRequests(releasingSleepMs);
            }

            ResponseReleasingAnimesAniListDto response;
            try {
                response = fetchReleasingPage(query, nPage, from, to);
            } catch (WebClientResponseException e) {
                log.warn("Giving up fetching releasing animes on page {}. Returning {} animes accumulated so far",
                        nPage, byMedia.size(), e);
                break;
            }

            if (response == null || response.data() == null || response.data().page() == null) {
                log.warn("Stopping pagination of releasing animes: null data received on page {}", nPage);
                break;
            }

            var page = response.data().page();
            if (page.airingSchedules() != null) {
                for (var schedule : page.airingSchedules()) {
                    var media = schedule.media();
                    // una respuesta guardada puede incluir episodios que ya salieron
                    if (schedule.airingAt() <= now) continue;
                    if (media == null || media.isAdult()) continue;
                    if (media.tags() != null && media.tags().stream().anyMatch(t -> "Kids".equals(t.name()) && t.rank() != null && t.rank() >= KIDS_TAG_MIN_RANK)) continue;
                    byMedia.putIfAbsent(media.id(), aniListAnimeMapper.toAnimeReleasing(schedule));
                }
            }
            hasNextPage = page.pageInfo() != null && page.pageInfo().hasNextPage();
            nPage++;
        } while (hasNextPage && nPage <= releasingMaxPages);

        return new ArrayList<>(byMedia.values());
    }

    private ResponseReleasingAnimesAniListDto fetchReleasingPage(String query, int page, long from, long to) {
        return withRateLimitRetries(page, () -> executeQuery(query,
                Map.of("page", page, "perPage", 50, "from", from, "to", to), Map.of("page", page), ResponseReleasingAnimesAniListDto.class));
    }

    private <T> T withRateLimitRetries(int page, Supplier<T> request) {
        int retries = 0;
        while (true) {
            try {
                return request.get();
            } catch (WebClientResponseException e) {
                if (e.getStatusCode().value() == 429 && retries < maxRetriesPerPage) {
                    retries++;
                    long retryAfterMs = resolveRetryAfterMs(e);
                    log.warn("Rate limited by AniList on page {} (attempt {} of {}). Retrying after {} ms",
                            page, retries, maxRetriesPerPage, retryAfterMs);
                    sleepBetweenRequests(retryAfterMs);
                } else {
                    throw e;
                }
            }
        }
    }

    private long resolveRetryAfterMs(WebClientResponseException e) {
        String retryAfter = e.getHeaders().getFirst(HttpHeaders.RETRY_AFTER);
        if (retryAfter != null) {
            try {
                return Long.parseLong(retryAfter) * 1000;
            } catch (NumberFormatException ignored) {
                log.debug("Invalid Retry-After header value '{}', using default", retryAfter);
            }
        }
        return retryAfter429Ms;
    }

    private void sleepBetweenRequests(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            log.warn("Interrupted while waiting between AniList requests", e);
        }
    }

    public List<AnimeCard> findUpcomingAnimeReleases(int cant) {
        final String query = String.format("""
                        query {
                          Page(perPage: %d) {
                            media(type: ANIME, status: NOT_YET_RELEASED, sort: [POPULARITY_DESC,TRENDING_DESC]) {
                              id
                              idMal
                              title {
                                romaji
                                english
                              }
                              coverImage {
                                extraLarge
                                large
                                medium
                                color
                              }
                            }
                          }
                        }
                
                """, cant);
        ResponseAnimeCardAniListDto response = executeQuery(query, null, ResponseAnimeCardAniListDto.class);

        if (response == null || response.data() == null) {
            return Collections.emptyList();
        }
        return response.data()
                .page()
                .media()
                .stream()
                .map(aniListAnimeMapper::toAnimeCard)
                .toList();
    }

    public List<AnimeCard> findSeasonTrendAnimes(int cant) {
        MediaSeason actualSeason = MediaSeason.current();
        int actualYear = LocalDate.now().getYear();
        final String query = String.format("""
                        query {
                          Page(perPage: %d) {
                            media(type: ANIME, sort: POPULARITY_DESC, season: %s, seasonYear: %d) {
                              id
                              idMal
                              title {
                                romaji
                                english
                              }
                              coverImage {
                                extraLarge
                                large
                                medium
                                color
                              }
                            }
                          }
                        }
                
                """, cant, actualSeason.toString(), actualYear);
        ResponseAnimeCardAniListDto response = executeQuery(query, null, ResponseAnimeCardAniListDto.class);

        if (response == null || response.data() == null) {
            return Collections.emptyList();
        }
        return response.data()
                .page()
                .media()
                .stream()
                .map(aniListAnimeMapper::toAnimeCard)
                .toList();
    }

    public List<AnimeCard> findMostValoratedAnimes(int cant) {
        final String query = String.format("""
                        query {
                          Page(perPage: %d) {
                            media(type: ANIME, sort: SCORE_DESC) {
                              id
                              idMal
                              title {
                                romaji
                                english
                              }
                              coverImage {
                                extraLarge
                                large
                                medium
                                color
                              }
                              format
                              averageScore
                              genres
                              description(asHtml: true)
                              bannerImage
                            }
                          }
                        }
                
                """, cant);
        ResponseAnimeCardAniListDto response = executeQuery(query, null, ResponseAnimeCardAniListDto.class);

        if (response == null || response.data() == null) {
            return Collections.emptyList();
        }
        return response.data()
                .page()
                .media()
                .stream()
                .map(aniListAnimeMapper::toAnimeCard)
                .toList();
    }

    public List<AnimeCard> findMostPopularAnimes(int cant) {
        final String query = String.format("""
                        query {
                          Page(perPage: %d) {
                            media(type: ANIME, sort: POPULARITY_DESC) {
                              id
                              idMal
                              title {
                                romaji
                                english
                              }
                              coverImage {
                                extraLarge
                                large
                                medium
                                color
                              }
                              format
                              averageScore
                              genres
                              description(asHtml: true)
                              bannerImage
                            }
                          }
                        }
                
                """, cant);
        ResponseAnimeCardAniListDto response = executeQuery(query, null, ResponseAnimeCardAniListDto.class);

        if (response == null || response.data() == null) {
            return Collections.emptyList();
        }
        return response.data()
                .page()
                .media()
                .stream()
                .map(aniListAnimeMapper::toAnimeCard)
                .toList();
    }

    @Cacheable(value = "tagsCache", unless = "#result == null")
    public List<Tag> findAllTags() {
        final String query = """
                        query {
                          MediaTagCollection {
                            name
                            description
                            isAdult
                          }
                        }
                """;
        ResponseTagsAniListDto response = executeQuery(query, null, ResponseTagsAniListDto.class);

        if (response == null || response.data() == null) {
            return Collections.emptyList();
        }
        return response.data()
                .mediaTagCollection()
                .stream()
                .map(aniListAnimeMapper::toTag)
                .toList();
    }

    @Cacheable(value = "genreAnimeCache", unless = "#result == null")
    public List<Genre> findAllGenres() {
        final String query = """
                        query {
                          GenreCollection
                        }
                """;
        ResponseGenresAniListDto response = executeQuery(query, null, ResponseGenresAniListDto.class);

        if (response == null || response.data() == null) {
            return Collections.emptyList();
        }
        return response.data()
                .genreCollection()
                .stream()
                .map(aniListAnimeMapper::toGenre)
                .toList();
    }

    @Cacheable(value = "filteredAnimesCache", key = "{#cant, #page, #name, #tags, #genres, #year, #season, #status}", unless = "#result == null")
    public List<AnimeCard> findAnimesByFilters(int cant, int page, String name, List<String> tags, List<String> genres, int year, String season, String status) {
        String query = """
                             query ($page: Int, $perPage: Int, $genre_in: [String], $tag_in: [String], $season: MediaSeason, $seasonYear: Int, $status: MediaStatus, $search: String) {
                               Page(page: $page, perPage: $perPage) {
                                 media(type: ANIME, genre_in: $genre_in, tag_in: $tag_in, season: $season, seasonYear: $seasonYear, status: $status, search: $search, sort: POPULARITY_DESC) {
                                   id
                                   idMal
                                   title {
                                     romaji
                                     english
                                   }
                                   coverImage {
                                     extraLarge
                                     large
                                     medium
                                     color
                                   }
                                 }
                               }
                             }
                """;

        Map<String, Object> variables = new HashMap<>();
        variables.put("perPage", cant);
        variables.put("page", Math.max(page, 1));

        if (name != null) {
            variables.put("search", name);
        }

        if (genres != null && !genres.isEmpty()) {
            variables.put("genre_in", genres);
        }

        if (tags != null && !tags.isEmpty()) {
            variables.put("tag_in", tags);
        }

        if (season != null) {
            variables.put("season", season);
        }

        if (year > 0) {
            variables.put("seasonYear", year);
        }

        if (status != null) {
            variables.put("status", status);
        }

        ResponseAnimeCardAniListDto response = executeQuery(query, variables, ResponseAnimeCardAniListDto.class);

        if (response == null || response.data() == null) {
            return Collections.emptyList();
        }
        return response.data()
                .page()
                .media()
                .stream()
                .map(aniListAnimeMapper::toAnimeCard)
                .toList();
    }

    /** Una página (50) de los animes más populares, para el catálogo de los juegos. */
    public List<CatalogEntry> findCatalogPage(int page) {
        String query = """
                query ($page: Int) {
                  Page(page: $page, perPage: 50) {
                    media(type: ANIME, isAdult: false, sort: POPULARITY_DESC) {
                      id
                      idMal
                      title { romaji english }
                      synonyms
                      genres
                      tags { name rank isMediaSpoiler isGeneralSpoiler }
                      seasonYear
                      startDate { year }
                      season
                      episodes
                      averageScore
                      format
                      source(version: 3)
                      studios(isMain: true) { nodes { name } }
                      relations { edges { relationType(version: 2) node { id type } } }
                    }
                  }
                }
                """;
        ResponseCatalogAniListDto response = withRateLimitRetries(page,
                () -> executeQuery(query, Map.of("page", page), ResponseCatalogAniListDto.class));
        if (response == null || response.data() == null || response.data().page() == null) {
            return Collections.emptyList();
        }
        return response.data().page().media().stream().map(aniListAnimeMapper::toCatalogEntry).toList();
    }

    /** Los personajes con más favoritos de un anime, de mayor a menor. */
    public List<FavouriteCharacter> findFavouriteCharacters(int animeId, int count) {
        String query = """
                query ($id: Int, $count: Int) {
                  Media(id: $id, type: ANIME) {
                    characters(sort: FAVOURITES_DESC, perPage: $count) {
                      nodes { name { full native alternative } image { large } }
                    }
                  }
                }
                """;
        var response = withRateLimitRetries(1, () -> executeQuery(query, Map.of("id", animeId, "count", count), ResponseGameCharacterAniListDto.class));
        return Optional.ofNullable(response).map(ResponseGameCharacterAniListDto::data).map(d -> d.media())
                .map(m -> m.characters()).map(c -> c.nodes()).stream().flatMap(List::stream)
                .filter(n -> n.name() != null && n.name().full() != null && n.image() != null && n.image().large() != null)
                .map(n -> new FavouriteCharacter(n.name().full(), java.util.stream.Stream.concat(
                                java.util.stream.Stream.ofNullable(n.name().nativeName()),
                                n.name().alternative() == null ? java.util.stream.Stream.empty() : n.name().alternative().stream())
                        .filter(name -> name != null && !name.isBlank()).toList(), n.image().large())).toList();
    }

    /** Capturas de los episodios disponibles en streaming; vacío si el anime no tiene. */
    public List<EpisodeThumbnail> findEpisodeThumbnails(int animeId) {
        String query = """
                query ($id: Int) {
                  Media(id: $id, type: ANIME) {
                    streamingEpisodes { title thumbnail }
                  }
                }
                """;
        var response = withRateLimitRetries(1, () -> executeQuery(query, Map.of("id", animeId), ResponseEpisodesAniListDto.class));
        if (response == null || response.data() == null || response.data().media() == null
                || response.data().media().streamingEpisodes() == null) {
            return List.of();
        }
        return response.data().media().streamingEpisodes().stream()
                .map(e -> new EpisodeThumbnail(e.title(), e.thumbnail())).toList();
    }
}
