package com.graso.anitrack.game.material;

import com.graso.anitrack.anime.model.FavouriteCharacter;
import com.graso.anitrack.game.GameFixtures;
import com.graso.anitrack.game.GameIntegrationTest;
import com.graso.anitrack.game.model.Difficulty;
import com.graso.anitrack.game.model.GameMaterial;
import com.graso.anitrack.game.model.GameType;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.when;

class OneDayMaterialTest extends GameIntegrationTest {

    @Autowired MaterialService service;

    /** Personajes usa 8 fáciles, 4 medios y 4 difíciles por día. */
    @Test
    void gathersEnoughForAWholeCharactersChallenge() {
        catalogRepository.saveAll(IntStream.rangeClosed(1, 300).mapToObj(i -> GameFixtures.anime(i, i).build()).toList());
        catalogService.invalidate();
        when(aniListClient.findFavouriteCharacters(anyInt(), anyInt())).thenAnswer(i -> IntStream.range(0, i.getArgument(1)).mapToObj(n ->
                new FavouriteCharacter("P" + n, List.of(), "https://s4.anilist.co/" + i.getArgument(0) + "-" + n + ".png")).toList());

        service.collectForOneDay(GameType.CHARACTERS);

        Map<Difficulty, Long> found = materialRepository.findByGameType(GameType.CHARACTERS).stream()
                .map(GameMaterial::getAnilistId).distinct().collect(Collectors.groupingBy(
                id -> Difficulty.of(catalogService.require(id).getPopularityRank()), Collectors.counting()));
        assertThat(found.get(Difficulty.EASY)).isGreaterThanOrEqualTo(8);
        assertThat(found.get(Difficulty.MEDIUM)).isGreaterThanOrEqualTo(4);
        assertThat(found.get(Difficulty.HARD)).isGreaterThanOrEqualTo(4);
        long animes = found.values().stream().mapToLong(Long::longValue).sum();
        assertThat(animes).isLessThanOrEqualTo(24);
        // varios personajes por anime: con uno, los fáciles se acaban en una semana
        assertThat(materialRepository.count()).isEqualTo(animes * 5);
    }
}
