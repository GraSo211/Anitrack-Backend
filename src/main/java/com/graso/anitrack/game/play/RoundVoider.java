package com.graso.anitrack.game.play;

import com.graso.anitrack.game.GameClock;
import com.graso.anitrack.game.engine.GameEngine;
import com.graso.anitrack.game.engine.RoundState;
import com.graso.anitrack.game.model.*;
import com.graso.anitrack.game.repository.DailyChallengeRepository;
import com.graso.anitrack.game.repository.GamePlayRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

/** Anula las rondas de hoy cuyo archivo dejó de cargar y da su puntaje completo a todos. */
@Component
@Slf4j
@RequiredArgsConstructor
public class RoundVoider {

    private final DailyChallengeRepository challengeRepository;
    private final GamePlayRepository playRepository;
    private final List<GameEngine> engines;
    private final GameClock clock;

    @Transactional
    public void voidRoundsUsing(UUID mediaToken) {
        for (DailyChallenge challenge : challengeRepository.findByDay(clock.today())) {
            for (ChallengeRound round : challenge.getRounds()) {
                if (!round.isVoided() && round.getPayload().contains(mediaToken.toString())) {
                    log.error("Se anula la ronda {} de {}: su archivo no carga", round.getPosition() + 1, challenge.getGameType());
                    round.markVoided();
                    compensate(challenge, round.getPosition());
                }
            }
        }
    }

    /** Quienes no la jugaron la saltean con puntaje completo; quienes ya la jugaron reciben la diferencia. */
    private void compensate(DailyChallenge challenge, int position) {
        int full = engines.stream().filter(e -> e.type() == challenge.getGameType()).findFirst().orElseThrow().maxPoints();
        for (GamePlay play : playRepository.findLockedByChallenge(challenge.getId())) {
            PlayState state = PlayState.parse(play.getState());
            RoundState round = state.round(position);
            if (round.closed() && round.points() < full) {
                play.addScore(full - round.points());
                play.saveState(state.with(position, round.close(full)).toJson());
            }
        }
    }
}
