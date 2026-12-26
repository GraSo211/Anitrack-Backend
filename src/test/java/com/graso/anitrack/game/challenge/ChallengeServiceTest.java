package com.graso.anitrack.game.challenge;

import com.graso.anitrack.game.GameFixtures;
import com.graso.anitrack.game.GameIntegrationTest;
import com.graso.anitrack.game.model.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.*;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

class ChallengeServiceTest extends GameIntegrationTest {

    @Autowired ChallengeService service;

    private void catalog(int size) {
        catalogRepository.saveAll(IntStream.rangeClosed(1, size).mapToObj(i -> GameFixtures.anime(i, i).build()).toList());
        catalogService.invalidate();
    }

    @Test
    void buildsAnidleFromTheCatalogWithoutSequels() {
        catalogRepository.save(GameFixtures.anime(1, 1).sequel(true).build());
        catalogRepository.save(GameFixtures.anime(2, 2).build());
        catalogService.invalidate();

        DailyChallenge challenge = service.getOrCreate(GameType.ANIDLE, TODAY);

        assertThat(challenge.isAvailable()).isTrue();
        assertThat(challenge.getRounds()).singleElement()
                .returns("{\"animeId\":2}", ChallengeRound::getPayload).returns(false, ChallengeRound::isAutomatic);
        assertThat(materialRepository.findAll()).singleElement().returns(TODAY, GameMaterial::getLastUsedOn);
    }

    @Test
    void concurrentCreationYieldsOneChallenge() throws Exception {
        catalog(30);
        CountDownLatch start = new CountDownLatch(1);
        Callable<UUID> visit = () -> {
            start.await();
            return service.getOrCreate(GameType.ANIDLE, TODAY).getId();
        };
        try (ExecutorService pool = Executors.newFixedThreadPool(4)) {
            List<Future<UUID>> visits = IntStream.range(0, 4).mapToObj(i -> pool.submit(visit)).toList();
            start.countDown();
            UUID first = visits.get(0).get(20, TimeUnit.SECONDS);
            for (Future<UUID> other : visits) {
                assertThat(other.get(20, TimeUnit.SECONDS)).isEqualTo(first);
            }
        }
        assertThat(challengeRepository.count()).isEqualTo(1);
    }

    @Test
    void unavailableWhenNothingFoundAndRetriesLater() {
        catalogRepository.save(GameFixtures.anime(99, 99).sequel(true).build()); // las secuelas no sirven
        catalogService.invalidate();
        assertThat(service.getOrCreate(GameType.ANIDLE, TODAY).isAvailable()).isFalse();
        catalog(5);
        assertThat(service.getOrCreate(GameType.ANIDLE, TODAY).isAvailable()).isFalse();

        clock.now = NOON.plusSeconds(601);

        assertThat(service.getOrCreate(GameType.ANIDLE, TODAY).isAvailable()).isTrue();
        assertThat(challengeRepository.count()).isEqualTo(1);
    }

    @Test
    void dayChangesAtArgentinaMidnight() {
        clock.now = Instant.parse("2026-12-26T02:59:59Z");
        assertThat(gameClock.today()).isEqualTo(LocalDate.of(2026, 12, 25));
        assertThat(gameClock.nextReset()).isEqualTo(Instant.parse("2026-12-26T03:00:00Z"));
        clock.now = Instant.parse("2026-12-26T03:00:00Z");
        assertThat(gameClock.today()).isEqualTo(LocalDate.of(2026, 12, 26));
    }
}
