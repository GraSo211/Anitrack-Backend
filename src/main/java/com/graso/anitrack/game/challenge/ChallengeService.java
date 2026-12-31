package com.graso.anitrack.game.challenge;

import com.graso.anitrack.game.GameClock;
import com.graso.anitrack.game.catalog.CatalogService;
import com.graso.anitrack.game.material.MaterialProvider;
import com.graso.anitrack.game.material.MaterialService;
import com.graso.anitrack.game.model.*;
import com.graso.anitrack.game.repository.DailyChallengeRepository;
import com.graso.anitrack.game.repository.GameMaterialRepository;
import com.graso.anitrack.game.repository.GamePlayRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.time.LocalDate;
import java.util.*;
import java.util.stream.Collectors;

@Service
@Slf4j
@RequiredArgsConstructor
public class ChallengeService {

    private static final Duration RETRY_UNAVAILABLE = Duration.ofMinutes(10);

    private final DailyChallengeRepository challengeRepository;
    private final GameMaterialRepository materialRepository;
    private final GamePlayRepository playRepository;
    private final MaterialService materialService;
    private final RoundSelector selector;
    private final CatalogService catalog;
    private final GameClock clock;
    private final TransactionTemplate transactionTemplate;

    /** El reto de ese día; si nadie lo preparó, se arma ahora. Puede quedar no disponible. */
    public DailyChallenge getOrCreate(GameType type, LocalDate day) {
        Optional<DailyChallenge> ready = challengeRepository.findByGameTypeAndDay(type, day).filter(this::isSettled);
        return ready.orElseGet(() -> build(type, day));
    }

    private boolean isSettled(DailyChallenge challenge) {
        return challenge.isAvailable() || (challenge.getCheckedAt() != null
                && challenge.getCheckedAt().plus(RETRY_UNAVAILABLE).isAfter(clock.now()));
    }

    /** Una construcción a la vez: evita descargas repetidas y que dos juegos elijan la misma franquicia. */
    private synchronized DailyChallenge build(GameType type, LocalDate day) {
        Optional<DailyChallenge> alreadyBuilt = challengeRepository.findByGameTypeAndDay(type, day).filter(this::isSettled);
        if (alreadyBuilt.isPresent()) {
            return alreadyBuilt.get();
        }
        if (catalog.isEmpty()) {
            return new DailyChallenge(type, day); // sin guardarlo: el catálogo se está cargando por primera vez
        }
        List<SelectedRound> rounds = findRounds(type, day);
        if (rounds.isEmpty()) {
            log.warn("No hay material para {} el {}", type, day);
        }
        try {
            return transactionTemplate.execute(status -> store(type, day, rounds));
        } catch (DataIntegrityViolationException e) {
            // otra instancia del servidor lo creó primero
            return challengeRepository.findByGameTypeAndDay(type, day).orElseThrow(() -> e);
        }
    }

    /**
     * Cambia una ronda por otro material de la misma dificultad.
     *
     * @throws IllegalStateException si el reto ya se puede jugar o no hay con qué cambiarla
     */
    public synchronized void replaceRound(UUID roundId) {
        DailyChallenge challenge = challengeRepository.findByRoundId(roundId)
                .orElseThrow(() -> new IllegalArgumentException("Esa ronda no existe"));
        requireReplaceable(challenge);
        ChallengeRound round = challenge.getRounds().stream().filter(r -> r.getId().equals(roundId)).findFirst().orElseThrow();
        MaterialProvider provider = materialService.provider(challenge.getGameType()).orElseThrow();
        // las franquicias del día incluyen la de esta ronda: así no vuelve a salir lo mismo
        SelectedRound replacement = selector.selectOne(provider, provider.plan().get(round.getPosition()),
                        challenge.getDay(), franchisesUsedOn(challenge.getDay()))
                .orElseThrow(() -> new IllegalStateException("Sale en el reto de mañana y no hay otro para cambiarlo: aprobá más material primero"));
        transactionTemplate.executeWithoutResult(status -> storeReplacement(challenge, round, replacement));
    }

    /** @return si había alguna ronda por cambiar en los retos que todavía no se pueden jugar */
    public synchronized boolean replaceUpcomingRoundsUsing(UUID materialId) {
        List<UUID> rounds = challengeRepository.findByDay(clock.today().plusDays(1)).stream()
                .flatMap(c -> c.getRounds().stream()).filter(r -> r.materials().contains(materialId))
                .map(ChallengeRound::getId).toList();
        rounds.forEach(this::replaceRound);
        return !rounds.isEmpty();
    }

    private void storeReplacement(DailyChallenge challenge, ChallengeRound round, SelectedRound replacement) {
        requireReplaceable(challenge);
        List<GameMaterial> released = materialRepository.findAllById(round.materials());
        released.forEach(GameMaterial::release);
        replacement.materials().forEach(m -> m.markUsed(challenge.getDay()));
        materialRepository.saveAll(released);
        materialRepository.saveAll(replacement.materials());
        round.replace(replacement.automatic(), replacement.payload(), replacement.materialIds());
        challengeRepository.save(challenge);
    }

    public boolean isReplaceable(DailyChallenge challenge) {
        return challenge.getDay().isAfter(clock.today()) && !playRepository.existsByChallengeId(challenge.getId());
    }

    private void requireReplaceable(DailyChallenge challenge) {
        if (!isReplaceable(challenge)) {
            throw new IllegalStateException("Ese reto ya se puede jugar: no se puede cambiar");
        }
    }

    private List<SelectedRound> findRounds(GameType type, LocalDate day) {
        Optional<MaterialProvider> provider = materialService.provider(type);
        if (provider.isEmpty()) {
            return List.of();
        }
        Set<Integer> used = franchisesUsedOn(day);
        // antes de rellenar una ronda difícil con un anime conocido, se busca material nuevo
        return selector.selectExact(provider.get(), day, used).orElseGet(() -> {
            materialService.collectForOneDay(type);
            return selector.select(provider.get(), day, used).orElse(List.of());
        });
    }

    private Set<Integer> franchisesUsedOn(LocalDate day) {
        return materialRepository.findByLastUsedOn(day).stream()
                .map(m -> catalog.find(m.getAnilistId())).flatMap(Optional::stream)
                .map(CatalogAnime::getFranchiseId).collect(Collectors.toSet());
    }

    private DailyChallenge store(GameType type, LocalDate day, List<SelectedRound> rounds) {
        DailyChallenge challenge = challengeRepository.findByGameTypeAndDay(type, day)
                .orElseGet(() -> new DailyChallenge(type, day));
        if (challenge.isAvailable()) {
            return challenge;
        }
        challenge.markChecked(clock.now());
        for (SelectedRound round : rounds) {
            challenge.addRound(round.difficulty(), round.automatic(), round.payload(), round.materialIds());
            round.materials().forEach(m -> m.markUsed(day));
            materialRepository.saveAll(round.materials());
        }
        return challengeRepository.saveAndFlush(challenge);
    }
}
