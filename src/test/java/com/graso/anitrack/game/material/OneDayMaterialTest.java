package com.graso.anitrack.game.material;

import com.graso.anitrack.anime.model.FavouriteCharacter;
import com.graso.anitrack.game.GameFixtures;
import com.graso.anitrack.game.GameIntegrationTest;
import com.graso.anitrack.game.challenge.ChallengeService;
import com.graso.anitrack.game.GameJson;
import com.graso.anitrack.game.engine.OpeningEngine;
import com.graso.anitrack.game.media.MediaService;
import com.graso.anitrack.game.model.Difficulty;
import com.graso.anitrack.game.model.GameMaterial;
import com.graso.anitrack.game.model.GameType;
import com.graso.anitrack.game.model.MaterialStatus;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.when;

class OneDayMaterialTest extends GameIntegrationTest {

    @Autowired MaterialService service;
    @Autowired ChallengeService challengeService;
    @MockitoSpyBean MediaService mediaService;

    /** Personajes usa 8 fáciles, 4 medios y 4 difíciles por día. */
    @Test
    void gathersEnoughForAWholeCharactersChallenge() {
        catalogRepository.saveAll(IntStream.rangeClosed(1, 600).mapToObj(i -> GameFixtures.anime(i, i).build()).toList());
        catalogService.invalidate();
        when(aniListClient.findFavouriteCharacters(anyInt(), anyInt())).thenAnswer(i -> IntStream.range(0, i.getArgument(1)).mapToObj(n ->
                new FavouriteCharacter("P" + n, List.of(), "https://s4.anilist.co/" + i.getArgument(0) + "-" + n + ".png")).toList());

        service.collectForOneDay(GameType.CHARACTERS);

        Map<Difficulty, Long> found = materialRepository.findByGameType(GameType.CHARACTERS).stream()
                .map(GameMaterial::getAnilistId).distinct().collect(Collectors.groupingBy(
                id -> Difficulty.ofFranchise(catalogService.require(id).getPopularityRank()), Collectors.counting()));
        assertThat(found.get(Difficulty.EASY)).isGreaterThanOrEqualTo(8);
        assertThat(found.get(Difficulty.MEDIUM)).isGreaterThanOrEqualTo(4);
        assertThat(found.get(Difficulty.HARD)).isGreaterThanOrEqualTo(4);
        long animes = found.values().stream().mapToLong(Long::longValue).sum();
        assertThat(animes).isLessThanOrEqualTo(24);
        // varios personajes por anime: con uno, los fáciles se acaban en una semana
        assertThat(materialRepository.count()).isEqualTo(animes * 5);
    }

    /** El banco guardado antes del video se actualiza sin perder cuándo se usó. */
    @Test
    void refreshesOpeningsSavedBeforeTheVideo() {
        catalogRepository.save(GameFixtures.anime(1, 1).build());
        catalogService.invalidate();
        GameMaterial old = new GameMaterial(GameType.OPENING, 1, MaterialStatus.APPROVED,
                "{\"animeId\":1,\"song\":\"A\",\"artist\":null,\"clips\":[\"" + UUID.randomUUID() + "\"]}");
        old.markUsed(TODAY);
        materialRepository.save(old);
        when(animeThemesClient.findFirstOpening(anyInt(), anyInt())).thenReturn(Optional.of(new AnimeThemesClient.Opening(
                "A", null, "https://a.animethemes.moe/A.ogg", "https://v.animethemes.moe/A.webm")));

        assertThat(service.refreshOutdated(GameType.OPENING, 0)).isEqualTo(1);
        assertThat(service.refreshOutdated(GameType.OPENING, 0)).isZero();

        GameMaterial refreshed = materialRepository.findById(old.getId()).orElseThrow();
        assertThat(GameJson.read(refreshed.getPayload(), OpeningEngine.Payload.class).video()).isNotNull();
        assertThat(refreshed.getLastUsedOn()).isEqualTo(TODAY);
    }

    /** Recién cambiadas las dificultades, el banco solo tiene animes conocidos: se busca material nuevo antes de usarlos. */
    @Test
    void looksForHarderMaterialBeforeUsingTheBestKnown() {
        catalogRepository.saveAll(IntStream.rangeClosed(1, 600).mapToObj(i -> GameFixtures.anime(i, i).build()).toList());
        catalogService.invalidate();
        when(aniListClient.findFavouriteCharacters(anyInt(), anyInt())).thenAnswer(i -> List.of(
                new FavouriteCharacter("P", List.of(), "https://s4.anilist.co/" + i.getArgument(0) + ".png"),
                new FavouriteCharacter("Narrator", List.of(), "https://s4.anilist.co/narrator.png")));
        IntStream.rangeClosed(1, 50).forEach(i -> materialRepository.save(new GameMaterial(GameType.CHARACTERS, i, MaterialStatus.APPROVED,
                "{\"name\":\"X\",\"alternatives\":[],\"animeId\":" + i + ",\"media\":\"" + UUID.randomUUID() + "\"}")));

        doReturn(true).when(mediaService).isReachable(any());

        challengeService.getOrCreate(GameType.CHARACTERS, TODAY);

        assertThat(materialRepository.findByLastUsedOn(TODAY)).hasSize(16)
                .allMatch(m -> m.getAnilistId() > 50).noneMatch(m -> m.getPayload().contains("Narrator"));
    }
}
