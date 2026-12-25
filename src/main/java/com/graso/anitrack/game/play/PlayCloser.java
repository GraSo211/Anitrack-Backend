package com.graso.anitrack.game.play;

import com.graso.anitrack.game.GameClock;
import com.graso.anitrack.game.model.GamePlay;
import com.graso.anitrack.game.repository.GamePlayRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Cierra las partidas que quedaron abiertas al terminar el día. Se llama pasado el margen de gracia. */
@Component
@RequiredArgsConstructor
public class PlayCloser {

    private final GamePlayRepository playRepository;
    private final GameClock clock;

    @Transactional
    public void closePreviousDays() {
        for (GamePlay play : playRepository.findByFinishedFalseAndChallengeDayBefore(clock.today())) {
            if (PlayService.hasProgress(play)) {
                play.finish(clock.now());
            } else {
                playRepository.delete(play);
            }
        }
    }
}
