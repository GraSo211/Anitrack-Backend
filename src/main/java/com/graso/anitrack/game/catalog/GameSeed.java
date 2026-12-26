package com.graso.anitrack.game.catalog;

import com.graso.anitrack.anime.model.EpisodeThumbnail;
import com.graso.anitrack.anime.model.FavouriteCharacter;
import com.graso.anitrack.game.GameJson;
import com.graso.anitrack.game.model.CatalogAnime;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.zip.GZIPInputStream;

/**
 * Datos de AniList incluidos en el programa (diciembre de 2026): los 1000 animes más populares, y los
 * personajes y capturas de los que pueden salir en un reto. AniList limita las consultas por IP y en un
 * alojamiento compartido la carga inicial no llega a completarse nunca.
 */
@Component
public class GameSeed {

    private static final String FILE = "/games/seed.json.gz";

    private record Anime(int anilistId, Integer malId, String romaji, String english, List<String> synonyms,
                         List<String> genres, List<String> tags, Integer year, Integer episodes, Integer score,
                         String season, String format, String source, String studio, int popularityRank,
                         int franchiseId, boolean sequel) {

        CatalogAnime toEntity() {
            return CatalogAnime.builder().anilistId(anilistId).malId(malId).romaji(romaji).english(english)
                    .synonyms(synonyms).genres(genres).tags(tags).year(year).episodes(episodes).score(score)
                    .season(season).format(format).source(source).studio(studio)
                    .popularityRank(popularityRank).franchiseId(franchiseId).sequel(sequel).build();
        }
    }

    private record Data(List<Anime> catalog, Map<Integer, List<FavouriteCharacter>> characters,
                        Map<Integer, List<EpisodeThumbnail>> episodes, List<List<String>> names) {
    }

    private final boolean enabled;
    private Data data;

    public GameSeed(@Value("${anitrack.games.seed:true}") boolean enabled) {
        this.enabled = enabled;
    }

    public List<CatalogAnime> catalog() {
        return data().catalog().stream().map(Anime::toEntity).toList();
    }

    /** Vacío si el anime no está incluido: hay que preguntarle a AniList. */
    public Optional<List<FavouriteCharacter>> characters(int animeId) {
        return Optional.ofNullable(data().characters().get(animeId));
    }

    public List<FavouriteCharacter> allCharacters() {
        return data().characters().values().stream().flatMap(List::stream).toList();
    }

    /** Personajes más populares de AniList, de mayor a menor; de cada uno, su nombre y después los alternativos. */
    public List<List<String>> popularNames() {
        return data().names();
    }

    /** Vacío si el anime no está incluido: hay que preguntarle a AniList. */
    public Optional<List<EpisodeThumbnail>> episodes(int animeId) {
        return Optional.ofNullable(data().episodes().get(animeId));
    }

    private synchronized Data data() {
        if (data == null) {
            data = enabled ? read() : new Data(List.of(), Map.of(), Map.of(), List.of());
        }
        return data;
    }

    private static Data read() {
        try (InputStream file = GameSeed.class.getResourceAsStream(FILE); GZIPInputStream json = new GZIPInputStream(file)) {
            return GameJson.read(new String(json.readAllBytes(), StandardCharsets.UTF_8), Data.class);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
