package com.graso.anitrack.game.ranking;

import com.graso.anitrack.game.GameIntegrationTest;
import com.graso.anitrack.game.model.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

class RankingServiceTest extends GameIntegrationTest {

    @Autowired RankingService service;

    @Test
    void tiesShareAPosition() {
        DailyChallenge today = challenge(GameType.ANIDLE, TODAY, "{}");
        play(account(1, "a"), today, 300, true);
        play(account(2, "c"), today, 200, true);
        play(account(3, "b"), today, 200, true);
        play(account(4, "d"), today, 100, true);

        RankingResponse ranking = service.top(GameType.ANIDLE, RankingPeriod.TODAY, null);

        assertThat(ranking.entries()).extracting(RankingEntry::position).containsExactly(1, 2, 2, 4);
        assertThat(ranking.entries()).extracting(RankingEntry::username).containsExactly("a", "b", "c", "d");
        assertThat(ranking.me()).isNull();
    }

    @Test
    void onlyFinishedPlaysOfAccountsInThatGame() {
        DailyChallenge today = challenge(GameType.ANIDLE, TODAY, "{}");
        play(guest(), today, 900, true);
        play(account(1, "abierta"), today, 800, false);
        play(account(2, "otro juego"), challenge(GameType.SCENE, TODAY, "{}"), 700, true);

        assertThat(service.top(GameType.ANIDLE, RankingPeriod.TODAY, null).entries()).isEmpty();
    }

    @Test
    void showsFiftyAndMyOwnPosition() {
        DailyChallenge today = challenge(GameType.ANIDLE, TODAY, "{}");
        for (int i = 1; i < 60; i++) {
            play(account(i, "u" + i), today, 10_000 - i, true);
        }
        GamePlayer me = account(99, "yo");
        play(me, today, 5, true);

        RankingResponse ranking = service.top(GameType.ANIDLE, RankingPeriod.TODAY, me);

        assertThat(ranking.entries()).hasSize(50);
        assertThat(ranking.me()).returns(60, RankingEntry::position).returns(5, RankingEntry::score);
    }

    @Test
    void monthStartsOnTheFirstAndTotalAddsEverything() {
        GamePlayer player = account(1, "a");
        play(player, challenge(GameType.ANIDLE, LocalDate.of(2026, 11, 30), "{}"), 1, true);
        play(player, challenge(GameType.ANIDLE, LocalDate.of(2026, 12, 1), "{}"), 10, true);
        play(player, challenge(GameType.ANIDLE, TODAY, "{}"), 100, true);

        assertThat(service.top(GameType.ANIDLE, RankingPeriod.TODAY, player).me().score()).isEqualTo(100);
        assertThat(service.top(GameType.ANIDLE, RankingPeriod.MONTH, player).me().score()).isEqualTo(110);
        assertThat(service.top(GameType.ANIDLE, RankingPeriod.TOTAL, player).me().score()).isEqualTo(111);
    }

    @Test
    void streakSurvivesUntilTodayEnds() {
        GamePlayer player = guest();
        play(player, challenge(GameType.ANIDLE, TODAY.minusDays(1), "{}"), 0, true);
        play(player, challenge(GameType.SCENE, TODAY.minusDays(2), "{}"), 0, true);
        assertThat(service.streak(player)).isEqualTo(2);

        play(player, challenge(GameType.ANIDLE, TODAY, "{}"), 0, true);
        assertThat(service.streak(player)).isEqualTo(3);
    }

    @Test
    void aMissedDayBreaksTheStreak() {
        GamePlayer player = guest();
        challenge(GameType.ANIDLE, TODAY.minusDays(1), "{}");
        play(player, challenge(GameType.ANIDLE, TODAY.minusDays(2), "{}"), 0, true);
        assertThat(service.streak(player)).isZero();
    }

    @Test
    void aDayWithoutGamesDoesNotBreakTheStreak() {
        GamePlayer player = guest();
        play(player, challenge(GameType.ANIDLE, TODAY, "{}"), 0, true);
        challenge(GameType.ANIDLE, TODAY.minusDays(1));
        play(player, challenge(GameType.ANIDLE, TODAY.minusDays(2), "{}"), 0, true);
        assertThat(service.streak(player)).isEqualTo(2);
    }

    @Test
    void newPlayersHaveNoStreak() {
        assertThat(service.streak(guest())).isZero();
    }
}
