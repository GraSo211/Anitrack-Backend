package com.graso.anitrack.game.catalog;

import com.graso.anitrack.game.model.CatalogAnime;
import com.graso.anitrack.game.model.Difficulty;
import com.graso.anitrack.game.repository.CatalogAnimeRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** Búsquedas sobre el catálogo, que se mantiene en memoria (unos 1.000 animes). */
@Service
@RequiredArgsConstructor
public class CatalogService {

    private static final int MIN_QUERY_LENGTH = 2;

    private final CatalogAnimeRepository repository;
    private volatile Snapshot snapshot;

    private record Indexed(CatalogAnime anime, List<String> names) {
    }

    private record Snapshot(List<Indexed> ordered, Map<Integer, CatalogAnime> byId) {
    }

    public void invalidate() {
        snapshot = null;
    }

    public List<CatalogOption> search(String query, int limit) {
        String wanted = TextNormalizer.normalize(query);
        if (wanted.length() < MIN_QUERY_LENGTH) {
            return List.of();
        }
        List<Indexed> all = snapshot().ordered();
        Stream<Indexed> prefix = all.stream().filter(i -> i.names().stream().anyMatch(n -> n.startsWith(wanted)));
        Stream<Indexed> inside = all.stream().filter(i ->
                i.names().stream().noneMatch(n -> n.startsWith(wanted)) && i.names().stream().anyMatch(n -> n.contains(wanted)));
        return Stream.concat(prefix, inside).limit(limit).map(i -> CatalogOption.from(i.anime())).toList();
    }

    public boolean isEmpty() {
        return snapshot().ordered().isEmpty();
    }

    public Optional<CatalogAnime> find(int id) {
        return Optional.ofNullable(snapshot().byId().get(id));
    }

    public CatalogAnime require(int id) {
        return find(id).orElseThrow(() -> new IllegalArgumentException("Ese anime no está en el catálogo"));
    }

    public boolean sameFranchise(int a, int b) {
        if (a == b) {
            return true;
        }
        Optional<CatalogAnime> first = find(a);
        Optional<CatalogAnime> second = find(b);
        return first.isPresent() && second.isPresent() && first.get().getFranchiseId() == second.get().getFranchiseId();
    }

    /** Animes de esa dificultad, del más al menos popular. Con {@code null}, todos los que pueden salir en un reto. */
    public List<CatalogAnime> byDifficulty(Difficulty difficulty) {
        return snapshot().ordered().stream().map(Indexed::anime)
                .filter(a -> {
                    Difficulty own = Difficulty.of(a.getPopularityRank());
                    return difficulty == null ? own != null : own == difficulty;
                })
                .toList();
    }

    private Snapshot snapshot() {
        Snapshot current = snapshot;
        if (current == null) {
            List<CatalogAnime> animes = repository.findAllByOrderByPopularityRankAsc();
            current = new Snapshot(
                    animes.stream().map(a -> new Indexed(a, names(a))).toList(),
                    animes.stream().collect(Collectors.toMap(CatalogAnime::getAnilistId, a -> a)));
            // un catálogo vacío no se recuerda: puede estar cargándose por primera vez
            snapshot = animes.isEmpty() ? null : current;
        }
        return current;
    }

    private static List<String> names(CatalogAnime anime) {
        return Stream.concat(Stream.of(anime.getRomaji(), anime.getEnglish()), anime.getSynonyms().stream())
                .filter(Objects::nonNull).map(TextNormalizer::normalize).filter(n -> !n.isEmpty()).distinct().toList();
    }
}
