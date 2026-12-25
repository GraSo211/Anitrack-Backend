package com.graso.anitrack.game.play;

import com.graso.anitrack.config.ForbiddenException;
import com.graso.anitrack.game.GameFixtures;
import com.graso.anitrack.game.GameIntegrationTest;
import com.graso.anitrack.game.GameJson;
import com.graso.anitrack.game.controller.dto.PlayResponse;
import com.graso.anitrack.game.engine.Submission;
import com.graso.anitrack.game.model.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.*;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PlayServiceTest extends GameIntegrationTest {

    @Autowired PlayService service;
    @Autowired PlayCloser closer;
    private GamePlayer player;

    @BeforeEach
    void setUp() {
        catalogRepository.save(GameFixtures.anime(100, 1).romaji("Secreto").english("Hidden").build());
        IntStream.rangeClosed(1, 40).forEach(i -> catalogRepository.save(GameFixtures.anime(i, 1 + i).build()));
        catalogService.invalidate();
        challenge(GameType.ANIDLE, TODAY, "{\"animeId\":100}");
        player = guest();
    }

    private PlayResponse submit(PlayResponse play, int animeId) {
        return service.submit(player, play.playId(), UUID.randomUUID(), play.currentRound(), Submission.anime(animeId));
    }

    @Test
    void sameRequestIdIsProcessedOnce() {
        PlayResponse play = service.start(player, GameType.ANIDLE);
        UUID request = UUID.randomUUID();

        PlayResponse first = service.submit(player, play.playId(), request, 0, Submission.anime(1));
        PlayResponse repeated = service.submit(player, play.playId(), request, 0, Submission.anime(1));

        assertThat(GameJson.write(repeated)).isEqualTo(GameJson.write(first));
        assertThat(jdbc.queryForObject("select count(*) from game_attempt", Integer.class)).isEqualTo(1);
    }

    @Test
    void repeatingTheWinningRequestStillReturnsTheResult() {
        PlayResponse play = service.start(player, GameType.ANIDLE);
        UUID request = UUID.randomUUID();
        service.submit(player, play.playId(), request, 0, Submission.anime(100));

        assertThat(service.submit(player, play.playId(), request, 0, Submission.anime(100)).score()).isEqualTo(10_000);
    }

    @Test
    void concurrentSubmitsScoreOnce() throws Exception {
        PlayResponse play = service.start(player, GameType.ANIDLE);
        UUID request = UUID.randomUUID();
        CountDownLatch start = new CountDownLatch(1);
        try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
            List<Future<PlayResponse>> clicks = IntStream.range(0, 2).mapToObj(i -> pool.submit(() -> {
                start.await();
                return service.submit(player, play.playId(), request, 0, Submission.anime(100));
            })).toList();
            start.countDown();
            for (Future<PlayResponse> click : clicks) {
                assertThat(click.get(20, TimeUnit.SECONDS).score()).isEqualTo(10_000);
            }
        }
        assertThat(playRepository.findById(play.playId()).orElseThrow().getScore()).isEqualTo(10_000);
    }

    @Test
    void staleRoundIsRejected() {
        PlayResponse play = service.start(player, GameType.ANIDLE);
        assertThatThrownBy(() -> service.submit(player, play.playId(), UUID.randomUUID(), 1, Submission.anime(1)))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void resumesWhereItWasAndCannotBeReplayed() {
        PlayResponse play = service.start(player, GameType.ANIDLE);
        submit(play, 1);
        PlayResponse resumed = service.start(player, GameType.ANIDLE);
        assertThat(resumed.playId()).isEqualTo(play.playId());
        assertThat(GameJson.write(resumed.round())).contains("\"attemptsLeft\":9");

        PlayResponse finished = submit(resumed, 100);
        assertThat(finished).returns(true, PlayResponse::finished).returns(9_000, PlayResponse::score);
        assertThat(GameJson.write(finished.summary())).contains("Secreto");
        assertThat(service.start(player, GameType.ANIDLE)).returns(true, PlayResponse::finished).returns(9_000, PlayResponse::score);
        assertThatThrownBy(() -> submit(play, 2)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void finishesWithinGracePeriod() {
        clock.now = Instant.parse("2026-12-26T02:50:00Z");
        PlayResponse play = service.start(player, GameType.ANIDLE);
        submit(play, 1);

        clock.now = Instant.parse("2026-12-26T03:59:00Z");
        assertThat(service.start(player, GameType.ANIDLE).day()).isEqualTo(TODAY);
        assertThat(submit(play, 100)).returns(9_000, PlayResponse::score).returns(TODAY, PlayResponse::day);
    }

    @Test
    void closesAfterGracePeriodKeepingItsPoints() {
        PlayResponse play = service.start(player, GameType.ANIDLE);
        submit(play, 1);

        clock.now = Instant.parse("2026-12-26T04:01:00Z");
        assertThatThrownBy(() -> submit(play, 100)).isInstanceOf(IllegalStateException.class).hasMessageContaining("terminó");
        assertThat(playRepository.findById(play.playId()).orElseThrow())
                .returns(true, GamePlay::isFinished).returns(0, GamePlay::getScore);
    }

    @Test
    void closerFinishesStartedPlaysAndDropsUntouchedOnes() {
        PlayResponse started = service.start(player, GameType.ANIDLE);
        submit(started, 1);
        PlayResponse untouched = service.start(guest(), GameType.ANIDLE);

        clock.now = Instant.parse("2026-12-26T04:05:00Z");
        closer.closePreviousDays();

        assertThat(playRepository.findById(started.playId()).orElseThrow().isFinished()).isTrue();
        assertThat(playRepository.findById(untouched.playId())).isEmpty();
    }

    @Test
    void cannotUseAnotherPlayersGame() {
        PlayResponse play = service.start(player, GameType.ANIDLE);
        assertThatThrownBy(() -> service.submit(guest(), play.playId(), UUID.randomUUID(), 0, Submission.anime(1)))
                .isInstanceOf(ForbiddenException.class);
    }

    @Test
    void voidedRoundGivesFullPoints() {
        DailyChallenge challenge = challengeRepository.findByGameTypeAndDay(GameType.ANIDLE, TODAY).orElseThrow();
        challenge.getRounds().get(0).markVoided();
        challengeRepository.save(challenge);

        assertThat(service.start(player, GameType.ANIDLE))
                .returns(10_000, PlayResponse::score).returns(true, PlayResponse::finished);
    }

    @Test
    void openRoundNeverLeaksSolution() {
        PlayResponse play = service.start(player, GameType.ANIDLE);
        assertThat(GameJson.write(play)).doesNotContain("Secreto", "Hidden", "animeId");
        assertThat(GameJson.write(submit(play, 1))).doesNotContain("Secreto", "Hidden", "animeId");
    }

    @Test
    void invalidAnswerDoesNotSpendAnAttempt() {
        PlayResponse play = service.start(player, GameType.ANIDLE);
        submit(play, 1);
        assertThatThrownBy(() -> submit(play, 1)).isInstanceOf(IllegalArgumentException.class);
        assertThat(GameJson.write(service.start(player, GameType.ANIDLE).round())).contains("\"attemptsLeft\":9");
    }

    @Test
    void limitsAnswersPerMinute() {
        PlayResponse play = service.start(player, GameType.ANIDLE);
        for (int i = 0; i < PlayRateLimiter.ANSWERS_PER_MINUTE; i++) {
            try {
                service.submit(player, play.playId(), UUID.randomUUID(), 7, Submission.anime(1));
            } catch (IllegalStateException expected) {
                // ronda equivocada a propósito: solo interesa el límite
            }
        }
        assertThatThrownBy(() -> submit(play, 1)).isInstanceOf(TooManyRequestsException.class);
    }
}
