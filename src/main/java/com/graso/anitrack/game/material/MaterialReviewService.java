package com.graso.anitrack.game.material;

import com.graso.anitrack.game.GameClock;
import com.graso.anitrack.game.catalog.CatalogService;
import com.graso.anitrack.game.challenge.ChallengeService;
import com.graso.anitrack.game.material.MaterialProvider.RoundPlan;
import com.graso.anitrack.game.model.*;
import com.graso.anitrack.game.repository.GameMaterialRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.*;

/** Revisión del banco de material por los admins. */
@Service
@RequiredArgsConstructor
public class MaterialReviewService {

    public static final int PAGE_SIZE = 20;

    public record Entry(GameMaterial material, CatalogAnime anime, Difficulty difficulty) {
    }

    public record Page(int total, List<Entry> entries) {
    }

    private final GameMaterialRepository repository;
    private final MaterialService materialService;
    private final ChallengeService challengeService;
    private final CatalogService catalog;
    private final GameClock clock;

    /** Alterna dificultades, de lo más popular a lo menos: revisar en orden abastece a todas por igual. */
    public Page list(GameType type, MaterialStatus status, int page) {
        Map<Difficulty, List<Entry>> byDifficulty = new EnumMap<>(Difficulty.class);
        entries(repository.findByGameTypeAndStatus(type, status)).stream()
                .sorted(Comparator.comparingInt(e -> e.anime().getPopularityRank()))
                .forEach(e -> byDifficulty.computeIfAbsent(e.difficulty(), d -> new ArrayList<>()).add(e));
        List<Entry> ordered = new ArrayList<>();
        int longest = byDifficulty.values().stream().mapToInt(List::size).max().orElse(0);
        for (int i = 0; i < longest; i++) {
            for (List<Entry> entries : byDifficulty.values()) {
                if (i < entries.size()) {
                    ordered.add(entries.get(i));
                }
            }
        }
        return new Page(ordered.size(), ordered.stream().skip((long) page * PAGE_SIZE).limit(PAGE_SIZE).toList());
    }

    /**
     * Al descartar algo que ya estaba elegido para mañana, primero se cambia esa ronda.
     *
     * @throws IllegalStateException si no hay con qué cambiarla; el material queda como estaba
     */
    public void changeStatus(UUID id, MaterialStatus status) {
        GameMaterial material = find(id);
        if (status == MaterialStatus.DISCARDED && challengeService.replaceUpcomingRoundsUsing(id)) {
            material = find(id); // el cambio de ronda lo modificó
        }
        material.changeStatus(status);
        repository.save(material);
    }

    private GameMaterial find(UUID id) {
        return repository.findById(id).orElseThrow(() -> new IllegalArgumentException("Ese material no existe"));
    }

    /** Días que alcanza lo aprobado sin repetir, según la dificultad más escasa. */
    public int daysLeft(GameType type) {
        MaterialProvider provider = materialService.provider(type).orElse(null);
        if (provider == null) {
            return 0;
        }
        LocalDate restedSince = clock.today().minusDays(GameRules.REPEAT_DAYS);
        List<Entry> ready = entries(repository.findByGameTypeAndStatus(type, MaterialStatus.APPROVED)).stream()
                .filter(e -> e.material().getLastUsedOn() == null || !e.material().getLastUsedOn().isAfter(restedSince)).toList();
        Map<Difficulty, Integer> perDay = new HashMap<>();
        for (RoundPlan plan : provider.plan()) {
            perDay.merge(plan.difficulty() == null ? Difficulty.EASY : plan.difficulty(), plan.materials(), Integer::sum);
        }
        boolean anyDifficulty = provider.plan().stream().allMatch(p -> p.difficulty() == null);
        return perDay.entrySet().stream()
                .mapToInt(need -> (int) ready.stream().filter(e -> anyDifficulty || e.difficulty() == need.getKey()).count() / need.getValue())
                .min().orElse(0);
    }

    /** Sin los animes que salieron del catálogo: ya no se pueden usar. */
    private List<Entry> entries(List<GameMaterial> materials) {
        return materials.stream().flatMap(m -> catalog.find(m.getAnilistId())
                .map(a -> new Entry(m, a, catalog.difficulty(m.getGameType(), a)))
                .filter(e -> e.difficulty() != null).stream()).toList();
    }
}
