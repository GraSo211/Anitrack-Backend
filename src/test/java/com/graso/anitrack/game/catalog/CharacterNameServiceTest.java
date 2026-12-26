package com.graso.anitrack.game.catalog;

import com.graso.anitrack.game.GameIntegrationTest;
import com.graso.anitrack.game.GameJson;
import com.graso.anitrack.game.engine.CharactersEngine;
import com.graso.anitrack.game.model.*;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class CharacterNameServiceTest extends GameIntegrationTest {

    private final GameSeed seed = new GameSeed(true);

    private CharacterNameService service() {
        return new CharacterNameService(seed, materialRepository);
    }

    @Test
    void suggestsByAnyWordOfTheName() {
        assertThat(service().search("tats", 10)).contains("Tatsumaki");
        assertThat(service().search("goj", 10)).contains("Satoru Gojou");
        assertThat(service().search("goku", 10)).anyMatch(n -> n.contains("Gokuu"));
        assertThat(service().search("goto", 10)).contains("Hitori Gotou");
        assertThat(service().search("gojo sato", 10)).contains("Satoru Gojou");
        assertThat(service().search("GÓJŌ", 10)).contains("Satoru Gojou");
        assertThat(service().search("go", 30)).hasSizeGreaterThan(10).doesNotHaveDuplicates();
    }

    @Test
    void needsTwoLettersAndRespectsTheLimit() {
        assertThat(service().search("g", 10)).isEmpty();
        assertThat(service().search("  ", 10)).isEmpty();
        assertThat(service().search("ma", 5)).hasSize(5);
        assertThat(service().search("zzzzqq", 5)).isEmpty();
    }

    /** Toda respuesta posible tiene que poder sugerirse. */
    @Test
    void everyPossibleAnswerIsIncluded() {
        materialRepository.save(new GameMaterial(GameType.CHARACTERS, 1, MaterialStatus.APPROVED,
                GameJson.write(new CharactersEngine.Item("Zyxwv Nuevo", List.of(), 1, UUID.randomUUID()))));
        assertThat(service().search("zyxw", 5)).containsExactly("Zyxwv Nuevo");
        seed.allCharacters().stream().filter(c -> c.name().length() > 2).forEach(c -> assertThat(service().search(c.name(), 50)).as(c.name()).contains(c.name()));
    }
}
