package com.graso.anitrack.profile;

import com.graso.anitrack.publiclist.PublicListEntry;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/** Lo que un perfil público muestra de una lista. Los animes para adultos no cuentan. */
public record ListSummary(
        Statistics statistics,
        /** Cuántos animes tienen cada nota, del 1 al 10. */
        List<Integer> scores,
        List<GenreCount> genres,
        /** Los que eligió su dueño, en su orden. */
        List<Title> favorites,
        List<Title> topRated,
        List<Title> watching
) {
    private static final int SHOWCASE = 6;

    public record Statistics(int numWatching, int numCompleted, int numOnHold, int numDropped, int numPlanToWatch,
                             int numTotal, int episodesWatched, double daysWatched, double meanScore) {
    }

    public record GenreCount(String name, int count, double percent) {
    }

    public record Title(int id, String title, String cover, int score, int episodesWatched, int episodes) {
    }

    public static ListSummary of(List<PublicListEntry> entries, List<Integer> favorites) {
        List<PublicListEntry> list = entries.stream().filter(entry -> !entry.adult()).toList();
        Map<String, Long> byStatus = list.stream().filter(entry -> entry.status() != null)
                .collect(Collectors.groupingBy(PublicListEntry::status, Collectors.counting()));
        List<PublicListEntry> scored = list.stream().filter(entry -> entry.score() > 0).toList();

        return new ListSummary(
                new Statistics(
                        count(byStatus, "watching"), count(byStatus, "completed"), count(byStatus, "on_hold"),
                        count(byStatus, "dropped"), count(byStatus, "plan_to_watch"), list.size(),
                        list.stream().mapToInt(PublicListEntry::episodesWatched).sum(),
                        round(list.stream().mapToLong(e -> (long) e.episodesWatched() * e.duration()).sum() / 86_400.0),
                        round(scored.stream().mapToInt(PublicListEntry::score).average().orElse(0))),
                IntStream.rangeClosed(1, 10)
                        .mapToObj(score -> (int) scored.stream().filter(entry -> entry.score() == score).count()).toList(),
                genres(list),
                favorites.stream().flatMap(id -> list.stream().filter(entry -> entry.id() == id).limit(1))
                        .map(ListSummary::title).toList(),
                showcase(scored, Comparator.comparing(PublicListEntry::score, Comparator.reverseOrder())
                        .thenComparing(PublicListEntry::title)),
                showcase(list.stream().filter(entry -> "watching".equals(entry.status())).toList(),
                        Comparator.comparing(PublicListEntry::updatedAt, Comparator.nullsLast(Comparator.reverseOrder()))));
    }

    private static List<GenreCount> genres(List<PublicListEntry> list) {
        long withGenres = list.stream().filter(entry -> !entry.genres().isEmpty()).count();
        return list.stream().flatMap(entry -> entry.genres().stream())
                .collect(Collectors.groupingBy(Function.identity(), Collectors.counting()))
                .entrySet().stream()
                .sorted(Map.Entry.<String, Long>comparingByValue().reversed().thenComparing(Map.Entry.comparingByKey()))
                .limit(SHOWCASE)
                .map(entry -> new GenreCount(entry.getKey(), entry.getValue().intValue(), round(100.0 * entry.getValue() / withGenres)))
                .toList();
    }

    private static List<Title> showcase(List<PublicListEntry> list, Comparator<PublicListEntry> order) {
        return list.stream().sorted(order).limit(SHOWCASE)
                .map(ListSummary::title).toList();
    }

    private static Title title(PublicListEntry e) {
        return new Title(e.id(), e.title(), e.cover(), e.score(), e.episodesWatched(), e.episodes());
    }

    private static int count(Map<String, Long> byStatus, String status) {
        return byStatus.getOrDefault(status, 0L).intValue();
    }

    private static double round(double value) {
        return Math.round(value * 10) / 10.0;
    }
}
