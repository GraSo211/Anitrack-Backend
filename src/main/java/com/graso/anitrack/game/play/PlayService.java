package com.graso.anitrack.game.play;

import com.graso.anitrack.config.ForbiddenException;
import com.graso.anitrack.game.GameClock;
import com.graso.anitrack.game.GameJson;
import com.graso.anitrack.game.challenge.ChallengeService;
import com.graso.anitrack.game.controller.dto.PlayResponse;
import com.graso.anitrack.game.controller.dto.PlayResponse.LastResult;
import com.graso.anitrack.game.controller.dto.PlayResponse.RoundSummary;
import com.graso.anitrack.game.engine.GameEngine;
import com.graso.anitrack.game.engine.RoundState;
import com.graso.anitrack.game.engine.StepResult;
import com.graso.anitrack.game.engine.Submission;
import com.graso.anitrack.game.model.*;
import com.graso.anitrack.game.repository.GameAttemptRepository;
import com.graso.anitrack.game.repository.GamePlayRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.time.LocalDate;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class PlayService {

    private final Map<GameType, GameEngine> engines;
    private final ChallengeService challengeService;
    private final GamePlayRepository playRepository;
    private final GameAttemptRepository attemptRepository;
    private final PlayRateLimiter rateLimiter;
    private final GameClock clock;
    private final TransactionTemplate transactionTemplate;

    public PlayService(List<GameEngine> engines, ChallengeService challengeService, GamePlayRepository playRepository,
                       GameAttemptRepository attemptRepository, PlayRateLimiter rateLimiter, GameClock clock,
                       TransactionTemplate transactionTemplate) {
        this.engines = new EnumMap<>(engines.stream().collect(Collectors.toMap(GameEngine::type, e -> e)));
        this.challengeService = challengeService;
        this.playRepository = playRepository;
        this.attemptRepository = attemptRepository;
        this.rateLimiter = rateLimiter;
        this.clock = clock;
        this.transactionTemplate = transactionTemplate;
    }

    /** Empieza la partida de hoy o retoma la que ya existe. */
    public PlayResponse start(GamePlayer player, GameType type) {
        LocalDate today = clock.today();
        Optional<PlayResponse> unfinished = transactionTemplate.execute(status -> resumeYesterday(player, type, today));
        if (unfinished.isPresent()) {
            return unfinished.get();
        }
        DailyChallenge challenge = challengeService.getOrCreate(type, today);
        if (!challenge.isAvailable()) {
            throw new IllegalStateException("Este juego no está disponible hoy");
        }
        try {
            return transactionTemplate.execute(status -> openPlay(player, challenge));
        } catch (DataIntegrityViolationException e) {
            // dos pestañas abiertas a la vez: la otra ya la creó
            return transactionTemplate.execute(status -> openPlay(player, challenge));
        }
    }

    public PlayResponse submit(GamePlayer player, UUID playId, UUID requestId, int round, Submission submission) {
        rateLimiter.check("answer:" + player.getId(), PlayRateLimiter.ANSWERS_PER_MINUTE);
        // vacío: el plazo terminó. Se lanza fuera de la transacción para no deshacer el cierre
        Optional<PlayResponse> response = transactionTemplate.execute(status -> process(player, playId, requestId, round, submission));
        return response.orElseThrow(() -> new IllegalStateException("El día de este reto ya terminó"));
    }

    private Optional<PlayResponse> resumeYesterday(GamePlayer player, GameType type, LocalDate today) {
        return playRepository.findByPlayerIdAndChallengeDay(player.getId(), today.minusDays(1)).stream()
                .filter(p -> p.getChallenge().getGameType() == type && !p.isFinished())
                .filter(p -> hasProgress(p) && !isExpired(p))
                .findFirst().map(p -> respond(p, null));
    }

    private PlayResponse openPlay(GamePlayer player, DailyChallenge challenge) {
        GamePlay play = playRepository.findByPlayerIdAndChallengeId(player.getId(), challenge.getId())
                .orElseGet(() -> playRepository.saveAndFlush(new GamePlay(player, challenge, clock.now())));
        skipVoidedRounds(play);
        return respond(play, null);
    }

    private Optional<PlayResponse> process(GamePlayer player, UUID playId, UUID requestId, int round, Submission submission) {
        GamePlay play = playRepository.findLocked(playId)
                .orElseThrow(() -> new IllegalArgumentException("Partida desconocida"));
        if (!play.getPlayer().getId().equals(player.getId())) {
            throw new ForbiddenException("Esta partida es de otro jugador");
        }
        // se busca con la partida ya bloqueada: un doble clic espera y encuentra la respuesta del primero
        Optional<GameAttempt> repeated = attemptRepository.findByPlayIdAndRequestId(playId, requestId);
        if (repeated.isPresent()) {
            return Optional.of(GameJson.read(repeated.get().getResponse(), PlayResponse.class));
        }
        if (play.isFinished()) {
            throw new IllegalStateException("Ya terminaste este reto");
        }
        if (isExpired(play)) {
            play.finish(clock.now());
            return Optional.empty();
        }
        skipVoidedRounds(play);
        if (play.isFinished() || round != play.getCurrentRound()) {
            throw new IllegalStateException("Esa ronda ya no está abierta");
        }

        PlayState state = PlayState.parse(play.getState());
        StepResult step = engine(play).submit(currentRound(play).getPayload(), state.round(round), submission);
        play.saveState(state.with(round, step.state()).toJson());
        if (step.state().closed()) {
            play.addScore(step.state().points());
            advance(play);
            skipVoidedRounds(play);
        }
        PlayResponse response = respond(play,
                new LastResult(step.correct(), step.state().closed(), step.state().points()));
        attemptRepository.save(new GameAttempt(play, requestId, GameJson.write(response)));
        return Optional.of(response);
    }

    private void skipVoidedRounds(GamePlay play) {
        while (!play.isFinished() && currentRound(play).isVoided()) {
            int points = engine(play).maxPoints();
            PlayState state = PlayState.parse(play.getState());
            int position = play.getCurrentRound();
            play.saveState(state.with(position, state.round(position).close(points)).toJson());
            play.addScore(points);
            advance(play);
        }
    }

    private void advance(GamePlay play) {
        play.advance();
        if (play.getCurrentRound() >= play.getChallenge().getRounds().size()) {
            play.finish(clock.now());
        }
    }

    private PlayResponse respond(GamePlay play, LastResult lastResult) {
        DailyChallenge challenge = play.getChallenge();
        GameEngine engine = engine(play);
        PlayState state = PlayState.parse(play.getState());
        List<RoundSummary> summary = challenge.getRounds().stream()
                .filter(r -> state.round(r.getPosition()).closed())
                .map(r -> {
                    RoundState round = state.round(r.getPosition());
                    return new RoundSummary(r.getPosition(), round.points(), r.isVoided(),
                            engine.view(r.getPayload(), round), engine.solution(r.getPayload(), round));
                }).toList();
        ChallengeRound open = play.isFinished() ? null : currentRound(play);
        return new PlayResponse(play.getId(), challenge.getGameType().slug(), challenge.getDay(), play.getScore(),
                challenge.getRounds().size(), play.getCurrentRound(), play.isFinished(),
                open == null || open.getDifficulty() == null ? null : open.getDifficulty().name(),
                open == null ? null : engine.view(open.getPayload(), state.round(open.getPosition())),
                lastResult, summary);
    }

    private static ChallengeRound currentRound(GamePlay play) {
        return play.getChallenge().getRounds().get(play.getCurrentRound());
    }

    private GameEngine engine(GamePlay play) {
        return engines.get(play.getChallenge().getGameType());
    }

    static boolean hasProgress(GamePlay play) {
        return play.getState() != null;
    }

    private boolean isExpired(GamePlay play) {
        return clock.now().isAfter(clock.startOf(play.getChallenge().getDay().plusDays(1))
                .plus(Duration.ofMinutes(GameRules.GRACE_MINUTES)));
    }
}
