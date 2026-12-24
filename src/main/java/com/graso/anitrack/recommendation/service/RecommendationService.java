package com.graso.anitrack.recommendation.service;

import com.graso.anitrack.anime.client.anilist.AniListClient;
import com.graso.anitrack.animelist.model.AnimeItem;
import com.graso.anitrack.animelist.model.Status;
import com.graso.anitrack.animelist.service.AnimeListService;
import com.graso.anitrack.recommendation.model.Recommendations;
import com.graso.anitrack.recommendation.model.Seed;
import lombok.AllArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@AllArgsConstructor
public class RecommendationService {

    private final AnimeListService animeListService;
    private final AniListClient aniListClient;

    public Recommendations getRecommendations(String token, int cant) {
        List<AnimeItem> list = animeListService.getAnimeListUseCase(token, null).animeList();
        List<Seed> seeds = RecommendationRanker.selectSeeds(list);
        if (seeds.isEmpty()) {
            return new Recommendations(0, List.of());
        }
        Set<Integer> listedMalIds = list.stream().map(AnimeItem::id).collect(Collectors.toSet());
        Set<Integer> completedMalIds = list.stream()
                .filter(item -> item.status() == Status.COMPLETED)
                .map(AnimeItem::id)
                .collect(Collectors.toSet());
        return new Recommendations(seeds.size(), RecommendationRanker.rank(
                seeds,
                aniListClient.findRecommendationsByMalIds(seeds.stream().map(Seed::malId).toList()),
                listedMalIds,
                completedMalIds,
                cant));
    }
}
