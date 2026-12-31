package com.graso.anitrack.game.challenge;

import com.graso.anitrack.game.catalog.CatalogService;
import com.graso.anitrack.game.material.MaterialProvider;
import com.graso.anitrack.game.material.MaterialProvider.RoundPlan;
import com.graso.anitrack.game.model.*;
import com.graso.anitrack.game.repository.GameMaterialRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.*;
import java.util.function.Predicate;
import java.util.random.RandomGenerator;

/**
 * Elige el material de un día. Para cada lugar prueba, en orden: aprobado descansado, pendiente
 * seguro, aprobado usado hace más tiempo, pendiente ya usado, y recién después material de otra dificultad. Lo que
 * quedó fuera de las dificultades del juego solo se usa si no hay nada más.
 */
@Component
@RequiredArgsConstructor
public class RoundSelector {

    private final GameMaterialRepository repository;
    private final CatalogService catalog;
    private final RandomGenerator random;

    /** Vacío si no se puede completar ni siquiera repitiendo material. */
    public Optional<List<SelectedRound>> select(MaterialProvider provider, LocalDate day, Set<Integer> usedFranchises) {
        return select(provider, new Picker(provider, day, usedFranchises, false));
    }

    /** Vacío si alguna ronda tendría que repetir material sin revisar o usar uno de otra dificultad. */
    public Optional<List<SelectedRound>> selectExact(MaterialProvider provider, LocalDate day, Set<Integer> usedFranchises) {
        return select(provider, new Picker(provider, day, usedFranchises, true));
    }

    private static Optional<List<SelectedRound>> select(MaterialProvider provider, Picker picker) {
        List<SelectedRound> rounds = new ArrayList<>();
        for (RoundPlan plan : provider.plan()) {
            Optional<SelectedRound> round = picker.pickRound(plan);
            if (round.isEmpty()) {
                return Optional.empty();
            }
            rounds.add(round.get());
        }
        return Optional.of(rounds);
    }

    /** Una sola ronda, para cambiar otra ya elegida. */
    public Optional<SelectedRound> selectOne(MaterialProvider provider, RoundPlan plan, LocalDate day, Set<Integer> usedFranchises) {
        return new Picker(provider, day, usedFranchises, false).pickRound(plan);
    }

    private class Picker {
        private static final Comparator<GameMaterial> OLDEST_FIRST =
                Comparator.comparing(GameMaterial::getLastUsedOn, Comparator.nullsFirst(Comparator.naturalOrder()));

        private final MaterialProvider provider;
        private final boolean exact;
        private final LocalDate restedSince;
        private final Set<Integer> franchises;
        private final List<GameMaterial> available;
        private final Map<UUID, Boolean> usable = new HashMap<>();

        Picker(MaterialProvider provider, LocalDate day, Set<Integer> usedFranchises, boolean exact) {
            this.provider = provider;
            this.exact = exact;
            this.restedSince = day.minusDays(GameRules.REPEAT_DAYS);
            this.franchises = new HashSet<>(usedFranchises);
            this.available = new ArrayList<>(repository.findByGameTypeAndStatusNot(provider.type(), MaterialStatus.DISCARDED));
            Collections.shuffle(available, Random.from(random));
        }

        Optional<SelectedRound> pickRound(RoundPlan plan) {
            List<GameMaterial> chosen = new ArrayList<>();
            for (int i = 0; i < plan.materials(); i++) {
                Optional<GameMaterial> next = pick(plan.difficulty());
                if (next.isEmpty()) {
                    return Optional.empty();
                }
                chosen.add(next.get());
            }
            return Optional.of(new SelectedRound(plan.difficulty(),
                    chosen.stream().anyMatch(m -> m.getStatus() != MaterialStatus.APPROVED),
                    provider.roundPayload(chosen), chosen));
        }

        private Optional<GameMaterial> pick(Difficulty difficulty) {
            Predicate<GameMaterial> approved = m -> m.getStatus() == MaterialStatus.APPROVED;
            Predicate<GameMaterial> pending = m -> m.getStatus() == MaterialStatus.PENDING;
            Predicate<GameMaterial> rested = m -> m.getLastUsedOn() == null || !m.getLastUsedOn().isAfter(restedSince);
            Predicate<GameMaterial> fits = m -> difficulty == null || difficulty(m) == difficulty;
            Predicate<GameMaterial> playable = m -> difficulty(m) != null;

            Optional<GameMaterial> best = first(approved.and(rested).and(fits), null)
                    .or(() -> first(pending.and(rested).and(fits).and(this::safe), null))
                    .or(() -> first(approved.and(fits), OLDEST_FIRST));
            if (exact || best.isPresent()) {
                return best;
            }
            return first(pending.and(fits).and(this::safe), OLDEST_FIRST)
                    .or(() -> first(approved.and(playable), OLDEST_FIRST))
                    .or(() -> first(pending.and(playable).and(this::safe), OLDEST_FIRST))
                    .or(() -> first(approved, OLDEST_FIRST))
                    .or(() -> first(pending.and(this::safe), OLDEST_FIRST));
        }

        private Optional<GameMaterial> first(Predicate<GameMaterial> condition, Comparator<GameMaterial> order) {
            var candidates = available.stream().filter(condition).filter(this::newFranchise);
            Optional<GameMaterial> chosen = (order == null ? candidates : candidates.sorted(order))
                    .filter(m -> usable.computeIfAbsent(m.getId(), id -> provider.isUsable(m.getPayload())))
                    .findFirst();
            chosen.ifPresent(m -> {
                available.remove(m);
                franchises.add(franchise(m));
            });
            return chosen;
        }

        private boolean safe(GameMaterial material) {
            return provider.safeForAutomatic(material.getPayload());
        }

        private boolean newFranchise(GameMaterial material) {
            Integer franchise = franchise(material);
            return franchise != null && !franchises.contains(franchise);
        }

        /** {@code null} si el anime ya no está en el catálogo: no se podría responder. */
        private Integer franchise(GameMaterial material) {
            return catalog.find(material.getAnilistId()).map(CatalogAnime::getFranchiseId).orElse(null);
        }

        private Difficulty difficulty(GameMaterial material) {
            return catalog.find(material.getAnilistId()).map(a -> catalog.difficulty(provider.type(), a)).orElse(null);
        }
    }
}
