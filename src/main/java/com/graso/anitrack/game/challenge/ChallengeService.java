package com.graso.anitrack.game.challenge;

import com.graso.anitrack.game.GameClock;
import com.graso.anitrack.game.catalog.CatalogService;
import com.graso.anitrack.game.material.MaterialProvider;
import com.graso.anitrack.game.material.MaterialService;
import com.graso.anitrack.game.model.*;
import com.graso.anitrack.game.repository.DailyChallengeRepository;
import com.graso.anitrack.game.repository.GameMaterialRepository;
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
    private static final int ON_DEMAND_MATERIAL = 10;

    private final DailyChallengeRepository challengeRepository;
    private final GameMaterialRepository materialRepository;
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

    private List<SelectedRound> findRounds(GameType type, LocalDate day) {
        Optional<MaterialProvider> provider = materialService.provider(type);
        if (provider.isEmpty()) {
            return List.of();
        }
        Set<Integer> used = franchisesUsedOn(day);
        return selector.select(provider.get(), day, used).orElseGet(() -> {
            materialService.collect(type, ON_DEMAND_MATERIAL, 0);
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
            challenge.addRound(round.difficulty(), round.automatic(), round.payload());
            round.materials().forEach(m -> m.markUsed(day));
            materialRepository.saveAll(round.materials());
        }
        return challengeRepository.saveAndFlush(challenge);
    }
}
