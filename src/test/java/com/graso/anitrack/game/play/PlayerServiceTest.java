package com.graso.anitrack.game.play;

import com.graso.anitrack.game.GameIntegrationTest;
import com.graso.anitrack.game.model.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

class PlayerServiceTest extends GameIntegrationTest {

    @Autowired PlayerService service;

    private static WebClientResponseException error(int status) {
        return WebClientResponseException.create(status, "x", null, null, null);
    }

    @Test
    void identifiesAccountByNumericMalId() {
        malUser("a", 7, "Viejo");
        malUser("b", 7, "Nuevo");

        GamePlayer first = service.resolve("a", null);
        GamePlayer second = service.resolve("b", null);

        assertThat(second.getId()).isEqualTo(first.getId());
        assertThat(second.getUsername()).isEqualTo("Nuevo");
        assertThat(playerRepository.count()).isEqualTo(1);
    }

    @Test
    void invalidTokenIsNotAnAccount() {
        when(malUserClient.getMyUser("falso")).thenThrow(error(401));
        UUID guest = UUID.randomUUID();

        assertThat(service.resolve("falso", guest).getMalUserId()).isNull();
        assertThatThrownBy(() -> service.resolve("falso", null)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void malDownFallsBackToGuest() {
        when(malUserClient.getMyUser("t")).thenThrow(error(503));

        assertThat(service.resolve("t", UUID.randomUUID()).getMalUserId()).isNull();
    }

    @Test
    void loginClaimsTodaysGuestPlays() {
        UUID guestId = UUID.randomUUID();
        GamePlayer guest = service.resolve(null, guestId);
        GamePlay play = play(guest, challenge(GameType.ANIDLE, TODAY, "{}"), 8000, true);
        malUser("t", 7, "Ana");

        GamePlayer account = service.resolve("t", guestId);

        assertThat(playRepository.findByPlayerIdAndChallengeId(account.getId(), play.getChallenge().getId()))
                .get().extracting(GamePlay::getScore).isEqualTo(8000);
    }

    @Test
    void openingTheHubAfterLoginAlsoClaims() {
        UUID guestId = UUID.randomUUID();
        play(service.resolve(null, guestId), challenge(GameType.ANIDLE, TODAY, "{}"), 8000, true);
        malUser("t", 7, "Ana");

        GamePlayer account = service.find("t", guestId).orElseThrow();

        assertThat(account.getMalUserId()).isEqualTo(7);
        assertThat(playRepository.findByPlayerIdAndChallengeDay(account.getId(), TODAY)).hasSize(1);
    }

    @Test
    void claimNeverReplacesAnAccountPlay() {
        UUID guestId = UUID.randomUUID();
        DailyChallenge challenge = challenge(GameType.ANIDLE, TODAY, "{}");
        play(account(7, "Ana"), challenge, 3000, true);
        play(service.resolve(null, guestId), challenge, 10000, true);
        malUser("t", 7, "Ana");

        GamePlayer account = service.resolve("t", guestId);

        assertThat(playRepository.findByPlayerIdAndChallengeId(account.getId(), challenge.getId()))
                .get().extracting(GamePlay::getScore).isEqualTo(3000);
    }

    @Test
    void claimIgnoresPreviousDays() {
        UUID guestId = UUID.randomUUID();
        play(service.resolve(null, guestId), challenge(GameType.ANIDLE, TODAY.minusDays(1), "{}"), 8000, true);
        malUser("t", 7, "Ana");

        GamePlayer account = service.resolve("t", guestId);

        assertThat(playRepository.findByPlayerIdAndChallengeDay(account.getId(), TODAY.minusDays(1))).isEmpty();
    }

    /** Empezó o terminó antes de la 01:00 un reto de ayer y recién entonces inició sesión. */
    @Test
    void claimsYesterdaysPlaysDuringTheGracePeriod() {
        UUID guestId = UUID.randomUUID();
        play(service.resolve(null, guestId), challenge(GameType.ANIDLE, TODAY.minusDays(1), "{}"), 8000, true);
        malUser("t", 7, "Ana");
        clock.now = gameClock.startOf(TODAY).plusSeconds(10 * 60);

        GamePlayer account = service.resolve("t", guestId);

        assertThat(playRepository.findByPlayerIdAndChallengeDay(account.getId(), TODAY.minusDays(1))).hasSize(1);
    }

    @Test
    void malOutageDoesNotLockOutSomeoneAlreadyIdentified() {
        malUser("t", 7, "Ana");
        GamePlayer account = service.resolve("t", null);
        cacheManager.getCache("gameIdentityCache").clear(); // pasaron los 5 minutos

        org.mockito.Mockito.doThrow(error(503)).when(malUserClient).getMyUser("t");
        assertThat(service.resolve("t", UUID.randomUUID()).getId()).isEqualTo(account.getId());

        cacheManager.getCache("gameIdentityCache").clear();
        org.mockito.Mockito.doThrow(error(401)).when(malUserClient).getMyUser("t");
        assertThat(service.resolve("t", UUID.randomUUID()).getMalUserId()).isNull();
    }

    @Test
    void findDoesNotCreateAnyone() {
        assertThat(service.find(null, UUID.randomUUID())).isEmpty();
        assertThat(service.find(null, null)).isEmpty();
        assertThat(playerRepository.count()).isZero();
    }
}
