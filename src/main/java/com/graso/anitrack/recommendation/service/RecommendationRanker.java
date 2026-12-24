package com.graso.anitrack.recommendation.service;

import com.graso.anitrack.anime.model.AnimeCard;
import com.graso.anitrack.animelist.model.AnimeItem;
import com.graso.anitrack.animelist.model.Status;
import com.graso.anitrack.recommendation.model.PartialDate;
import com.graso.anitrack.recommendation.model.Recommendation;
import com.graso.anitrack.recommendation.model.RecommendedAnime;
import com.graso.anitrack.recommendation.model.Seed;
import com.graso.anitrack.recommendation.model.SeedMedia;

import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Selección de semillas y puntuación de candidatos. Sin red ni estado. */
public final class RecommendationRanker {

    static final int MAX_SEEDS = 25;
    private static final int MIN_SEED_SCORE = 7;
    private static final double UNSCORED_WEIGHT = 0.7;
    private static final double GENRE_BOOST = 0.5;
    private static final int MAX_BECAUSE_OF = 2;

    private RecommendationRanker() {
    }

    public static List<Seed> selectSeeds(List<AnimeItem> list) {
        List<AnimeItem> liked = list.stream()
                .filter(item -> scoreOf(item) >= MIN_SEED_SCORE)
                .filter(item -> item.status() != Status.DROPPED && item.status() != Status.PLAN_TO_WATCH)
                .toList();
        if (liked.isEmpty()) {
            liked = list.stream()
                    .filter(item -> item.status() == Status.COMPLETED && scoreOf(item) == 0)
                    .toList();
        }
        return liked.stream()
                .sorted(Comparator.comparingInt(RecommendationRanker::scoreOf).reversed()
                        .thenComparingInt(AnimeItem::id))
                .limit(MAX_SEEDS)
                .map(item -> new Seed(item.id(), item.title(),
                        scoreOf(item) > 0 ? scoreOf(item) / 10.0 : UNSCORED_WEIGHT))
                .toList();
    }

    public static List<Recommendation> rank(List<Seed> seeds, List<SeedMedia> media,
                                            Set<Integer> excludedMalIds, Set<Integer> completedMalIds,
                                            int cant) {
        Map<Integer, Seed> seedsByMalId = seeds.stream()
                .collect(Collectors.toMap(Seed::malId, Function.identity(), (a, b) -> a));
        Map<String, Double> genreWeights = new HashMap<>();
        Map<Integer, Candidate> candidates = new HashMap<>();

        for (SeedMedia seedMedia : media) {
            Seed seed = seedsByMalId.get(seedMedia.idMal());
            if (seed == null) continue;
            seedMedia.genres().forEach(genre -> genreWeights.merge(genre, seed.weight(), Double::sum));

            for (RecommendedAnime recommended : seedMedia.recommendations()) {
                AnimeCard anime = recommended.anime();
                if (anime.idMal() != null
                        && (excludedMalIds.contains(anime.idMal()) || seedsByMalId.containsKey(anime.idMal()))) {
                    continue;
                }
                if (!hasCompletedPrequel(recommended.prequelMalIds(), completedMalIds)) continue;
                candidates.computeIfAbsent(anime.id(), id -> new Candidate(anime, new HashMap<>()))
                        .contributions()
                        .merge(seed, seed.weight() * Math.log1p(recommended.rating()), Math::max);
            }
        }

        double maxGenreWeight = genreWeights.values().stream().mapToDouble(Double::doubleValue).max().orElse(0);

        return candidates.values().stream()
                .map(candidate -> new Scored(candidate, score(candidate, genreWeights, maxGenreWeight)))
                .sorted(Comparator.comparingDouble(Scored::score).reversed()
                        .thenComparing(s -> s.candidate().anime().averageScore(),
                                Comparator.nullsLast(Comparator.<Integer>reverseOrder()))
                        .thenComparingInt(s -> s.candidate().anime().id()))
                .limit(cant)
                .map(s -> new Recommendation(s.candidate().anime(), becauseOf(s.candidate(), seeds)))
                .toList();
    }

    /**
     * Precuela que obliga a haberla visto: un anime que no sea OVA ni MUSIC, estrenado antes
     * que el candidato. Si no se puede saber que es anterior, no cuenta.
     */
    public static boolean isRelevantPrequel(String relationType, String type, String format,
                                            PartialDate prequelStart, PartialDate candidateStart) {
        return "PREQUEL".equals(relationType)
                && "ANIME".equals(type)
                && !"OVA".equals(format)
                && !"MUSIC".equals(format)
                && isBefore(prequelStart, candidateStart);
    }

    private static boolean isBefore(PartialDate prequel, PartialDate candidate) {
        if (prequel == null || prequel.year() == null) return false;
        // un candidato sin fecha todavía no se ha anunciado: cualquier precuela fechada es anterior
        if (candidate == null || candidate.year() == null) return true;
        if (!prequel.year().equals(candidate.year())) return prequel.year() < candidate.year();
        if (prequel.month() == null || candidate.month() == null) return false;
        if (!prequel.month().equals(candidate.month())) return prequel.month() < candidate.month();
        return prequel.day() != null && candidate.day() != null && prequel.day() < candidate.day();
    }

    /** Basta una: AniList lista versiones alternativas de la misma precuela (serie y película). */
    private static boolean hasCompletedPrequel(List<Integer> prequelMalIds, Set<Integer> completedMalIds) {
        return prequelMalIds.isEmpty()
                || prequelMalIds.stream().anyMatch(id -> id != null && completedMalIds.contains(id));
    }

    private static double score(Candidate candidate, Map<String, Double> genreWeights, double maxGenreWeight) {
        double base = candidate.contributions().values().stream()
                .sorted() // suma en orden fijo: el redondeo no depende del orden de iteración
                .mapToDouble(Double::doubleValue)
                .sum();
        List<String> genres = candidate.anime().genres();
        double affinity = maxGenreWeight == 0 ? 0 : genres.stream()
                .mapToDouble(genre -> genreWeights.getOrDefault(genre, 0.0) / maxGenreWeight)
                .average()
                .orElse(0);
        return base * (1 + GENRE_BOOST * affinity);
    }

    /** Recorre las semillas en su orden para que los empates sean deterministas. */
    private static List<String> becauseOf(Candidate candidate, List<Seed> seeds) {
        return seeds.stream()
                .filter(candidate.contributions()::containsKey)
                .sorted(Comparator.comparingDouble((Seed seed) -> candidate.contributions().get(seed)).reversed())
                .limit(MAX_BECAUSE_OF)
                .map(Seed::title)
                .toList();
    }

    private static int scoreOf(AnimeItem item) {
        return item.score() != null ? item.score() : 0;
    }

    private record Candidate(AnimeCard anime, Map<Seed, Double> contributions) {
    }

    private record Scored(Candidate candidate, double score) {
    }
}
