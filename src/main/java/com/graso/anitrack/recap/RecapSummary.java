package com.graso.anitrack.recap;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Los números del año. Lo que no tiene datos suficientes queda en null o vacío y no se muestra. */
public record RecapSummary(
        int animes,
        int episodes,
        long minutes,
        List<Count> genres,
        Studio studio,
        List<Title> topRated,
        Title longest,
        Scores scores
) {
    private static final int SHOWCASE = 5;
    private static final int MIN_SCORED = 3;
    /** MyAnimeList las mezcla con los géneros, pero dicen a quién apunta la revista, no de qué trata. */
    private static final Set<String> DEMOGRAPHICS = Set.of("Shounen", "Seinen", "Shoujo", "Josei", "Kids");

    public record Count(String name, int count) {
    }

    public record Title(int id, String title, String cover, int score, int episodes, long minutes) {
    }

    public record Studio(String name, int count, List<Title> animes) {
    }

    /** Mi nota media y la de MyAnimeList, sobre los mismos animes. */
    public record Scores(double mine, double community, int count) {
    }

    public static RecapSummary of(List<RecapEntry> list) {
        return new RecapSummary(
                list.size(),
                list.stream().mapToInt(RecapEntry::seenEpisodes).sum(),
                list.stream().mapToLong(RecapEntry::seenSeconds).sum() / 60,
                ranking(list, RecapEntry::genres).stream().filter(genre -> !DEMOGRAPHICS.contains(genre.name())).limit(SHOWCASE).toList(),
                studio(list),
                best(list.stream().filter(entry -> entry.score() > 0).toList()),
                list.stream().filter(entry -> entry.seenSeconds() > 0)
                        .max(Comparator.comparingLong(RecapEntry::seenSeconds)).map(RecapSummary::title).orElse(null),
                scores(list));
    }

    private static List<Count> ranking(List<RecapEntry> list, Function<RecapEntry, List<String>> names) {
        return list.stream().flatMap(entry -> names.apply(entry).stream().distinct())
                .collect(Collectors.groupingBy(Function.identity(), Collectors.counting()))
                .entrySet().stream()
                .sorted(Map.Entry.<String, Long>comparingByValue().reversed().thenComparing(Map.Entry.comparingByKey()))
                .map(entry -> new Count(entry.getKey(), entry.getValue().intValue()))
                .toList();
    }

    /** Un estudio con un solo anime no dice nada del año. */
    private static Studio studio(List<RecapEntry> list) {
        return ranking(list, RecapEntry::studios).stream().findFirst().filter(top -> top.count() > 1)
                .map(top -> new Studio(top.name(), top.count(),
                        best(list.stream().filter(entry -> entry.studios().contains(top.name())).toList())))
                .orElse(null);
    }

    private static List<Title> best(List<RecapEntry> list) {
        return list.stream()
                .sorted(Comparator.comparingInt(RecapEntry::score).reversed()
                        .thenComparing(Comparator.comparingDouble(RecapEntry::meanScore).reversed())
                        .thenComparing(RecapEntry::title))
                .limit(SHOWCASE).map(RecapSummary::title).toList();
    }

    private static Scores scores(List<RecapEntry> list) {
        List<RecapEntry> both = list.stream().filter(entry -> entry.score() > 0 && entry.meanScore() > 0).toList();
        return both.size() < MIN_SCORED ? null : new Scores(
                round(both.stream().mapToInt(RecapEntry::score).average().orElseThrow()),
                round(both.stream().mapToDouble(RecapEntry::meanScore).average().orElseThrow()), both.size());
    }

    private static Title title(RecapEntry e) {
        return new Title(e.id(), e.title(), e.cover(), e.score(), e.seenEpisodes(), e.seenSeconds() / 60);
    }

    private static double round(double value) {
        return Math.round(value * 10) / 10.0;
    }
}
