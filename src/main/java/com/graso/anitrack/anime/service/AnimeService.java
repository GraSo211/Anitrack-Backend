package com.graso.anitrack.anime.service;

import com.graso.anitrack.administrator.service.HiddenAiringAnimeService;
import com.graso.anitrack.anime.client.anilist.AniListClient;
import com.graso.anitrack.anime.model.*;
import lombok.AllArgsConstructor;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
@AllArgsConstructor
public class AnimeService {
    private final AniListClient aniListClient;
    private final HiddenAiringAnimeService hiddenAiringAnimeService;

    public Anime getById(int id) {
        Anime anime = aniListClient.findById(id);
        anime.keepOnlyAnimeRelations();
        return anime;
    }

    public PageResult<AnimeCharacter> getCharacters(int id, int page) {
        return aniListClient.findCharacters(id, page);
    }

    public PageResult<StaffMember> getStaff(int id, int page) {
        return aniListClient.findStaff(id, page);
    }

    public Anime getByMalId(int id) {
        Anime anime = aniListClient.findByMalId(id);
        anime.keepOnlyAnimeRelations();
        return anime;
    }

    public List<Anime> getByMalIds(List<Integer> ids) {
        return aniListClient.findByMalIds(ids).stream()
                .map(anime -> {
                    anime.keepOnlyAnimeRelations();
                    return anime;
                })
                .toList();
    }

    public Map<String, String> getBanner() {
        return aniListClient.fetchBannerImage();
    }

    @Cacheable(value = "topSeasonCache", unless = "#result == null")
    public AnimeTopSeason getTopSeasonAnime() {
        List<AnimeTopSeason> candidates = aniListClient.findTopSeasonAnime();

        return candidates.stream()
                .filter(c -> c.bannerImage() != null)
                .sorted(Comparator
                        .comparing(AnimeTopSeason::averageScore,
                                Comparator.nullsLast(Comparator.reverseOrder()))
                        .thenComparing(AnimeTopSeason::popularity,
                                Comparator.nullsLast(Comparator.reverseOrder())))
                .findFirst()
                .orElse(null);
    }

    public List<AnimeReleasing> getReleasingAnimes() {
        Set<Integer> hidden = hiddenAiringAnimeService.getHiddenIds();
        return aniListClient.findReleasingAnimes().stream()
                .filter(a -> !hidden.contains(a.id()))
                .toList();
    }

    public List<AnimeCard> getUpcomingAnimeReleases(int cant) {
        return aniListClient.findUpcomingAnimeReleases(cant);
    }

    public List<AnimeCard> getSeasonTrendAnimes(int cant) {
        return aniListClient.findSeasonTrendAnimes(cant);
    }

    public List<AnimeCard> getMostValoratedAnimes(int cant) {
        return aniListClient.findMostValoratedAnimes(cant);
    }

    public List<AnimeCard> getMostPopularAnimes(int cant) {
        return aniListClient.findMostPopularAnimes(cant);
    }

    public List<AnimeCard> getSimilarAnimes(int id, int cant) {
        return aniListClient.findSimilarAnimes(id).stream().limit(cant).toList();
    }

    public List<Tag> getTags() {
        return aniListClient.findAllTags();
    }

    public List<Genre> getGenres() {
        return aniListClient.findAllGenres();
    }

    public List<AnimeCard> getFilteredAnimes(int cant, int page, String name, List<String> tags, List<String> genres, int year, String season, String status) {
        return aniListClient.findAnimesByFilters(cant, page, name, tags, genres, year, season, status);
    }
}
