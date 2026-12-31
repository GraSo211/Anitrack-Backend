package com.graso.anitrack.game.material;

import com.graso.anitrack.anime.client.anilist.AniListClient;
import com.graso.anitrack.game.GameJson;
import com.graso.anitrack.game.catalog.GameSeed;
import com.graso.anitrack.game.engine.CharactersEngine;
import com.graso.anitrack.game.engine.CharactersEngine.Item;
import com.graso.anitrack.game.media.MediaKind;
import com.graso.anitrack.game.media.MediaService;
import com.graso.anitrack.game.model.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;

@Component
@RequiredArgsConstructor
public class CharactersMaterialProvider implements MaterialProvider {

    /** Imagen genérica de AniList para personajes sin retrato. */
    private static final String NO_PORTRAIT = "default.jpg";

    /** AniList lo guarda como un personaje más, con la misma imagen en todos los animes: no se puede adivinar. */
    private static final String NARRATOR = "Narrator";

    /** Con uno solo, los pocos animes fáciles se repetirían cada semana. */
    private static final int PER_ANIME = 5;

    private final AniListClient aniListClient;
    private final GameSeed seed;
    private final MediaService mediaService;

    @Override
    public GameType type() {
        return GameType.CHARACTERS;
    }

    @Override
    public MaterialStatus initialStatus() {
        return MaterialStatus.APPROVED;
    }

    @Override
    public Optional<String> findPayload(CatalogAnime anime) {
        return findPayloads(anime).stream().findFirst();
    }

    @Override
    public List<String> findPayloads(CatalogAnime anime) {
        return seed.characters(anime.getAnilistId())
                .orElseGet(() -> aniListClient.findFavouriteCharacters(anime.getAnilistId(), PER_ANIME)).stream()
                .filter(c -> !c.image().endsWith(NO_PORTRAIT) && !c.name().equals(NARRATOR))
                .map(c -> GameJson.write(new Item(c.name(), c.alternatives(), anime.getAnilistId(),
                        mediaService.register(c.image(), MediaKind.IMAGE)))).toList();
    }

    @Override
    public boolean safeForAutomatic(String payload) {
        return true;
    }

    @Override
    public boolean isUsable(String payload) {
        Item item = GameJson.read(payload, Item.class);
        return !item.name().equals(NARRATOR) && mediaService.isReachable(item.media());
    }

    @Override
    public Preview preview(String payload) {
        Item item = GameJson.read(payload, Item.class);
        return new Preview(item.name(), List.of(item.media()), null);
    }

    @Override
    public List<RoundPlan> plan() {
        return GameRules.CHARACTER_ROUNDS.stream().map(d -> new RoundPlan(d, GameRules.PORTRAITS)).toList();
    }

    @Override
    public String roundPayload(List<GameMaterial> materials) {
        return GameJson.write(new CharactersEngine.Payload(
                materials.stream().map(m -> GameJson.read(m.getPayload(), Item.class)).toList()));
    }
}
