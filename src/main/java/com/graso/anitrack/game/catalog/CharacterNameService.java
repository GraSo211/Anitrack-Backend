package com.graso.anitrack.game.catalog;

import com.graso.anitrack.game.GameJson;
import com.graso.anitrack.game.engine.CharactersEngine;
import com.graso.anitrack.game.engine.NameMatcher;
import com.graso.anitrack.game.model.GameType;
import com.graso.anitrack.game.repository.GameMaterialRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.*;
import java.util.stream.Stream;

/** Sugiere nombres de personajes mientras se escribe. Nunca dice de qué anime son: eso también se adivina. */
@Service
@RequiredArgsConstructor
public class CharacterNameService {

    private static final int MIN_QUERY_LENGTH = 2;
    private static final Duration REFRESH = Duration.ofHours(1);

    /** @param words palabras del nombre y después las de cada nombre alternativo */
    private record Indexed(String name, List<List<String>> words) {
    }

    private final GameSeed seed;
    private final GameMaterialRepository materials;
    private volatile List<Indexed> index;
    private volatile Instant loadedAt = Instant.MIN;

    public List<String> search(String query, int limit) {
        List<String> wanted = NameMatcher.parts(query);
        if (String.join("", wanted).length() < MIN_QUERY_LENGTH) {
            return List.of();
        }
        List<Indexed> all = index();
        // primero por el nombre que se muestra, después por los alternativos
        return Stream.concat(
                        all.stream().filter(i -> startsWords(wanted, i.words().get(0))),
                        all.stream().filter(i -> i.words().stream().skip(1).anyMatch(words -> startsWords(wanted, words))))
                .map(Indexed::name).distinct().limit(limit).toList();
    }

    /** Cada palabra escrita es el comienzo de otra palabra del nombre, en cualquier orden. */
    private static boolean startsWords(List<String> wanted, List<String> words) {
        List<String> remaining = new ArrayList<>(words);
        for (String prefix : wanted) {
            Optional<String> found = remaining.stream().filter(w -> w.startsWith(prefix)).findFirst();
            if (found.isEmpty()) {
                return false;
            }
            remaining.remove(found.get());
        }
        return true;
    }

    private List<Indexed> index() {
        List<Indexed> current = index;
        if (current == null || loadedAt.plus(REFRESH).isBefore(Instant.now())) {
            current = load();
            index = current;
            loadedAt = Instant.now();
        }
        return current;
    }

    private List<Indexed> load() {
        Map<String, List<String>> names = new LinkedHashMap<>();
        seed.popularNames().forEach(n -> names.putIfAbsent(n.get(0), n.subList(1, n.size())));
        seed.allCharacters().forEach(c -> names.putIfAbsent(c.name(), c.alternatives()));
        // los que se sumaron después: toda respuesta posible tiene que poder sugerirse
        materials.findByGameType(GameType.CHARACTERS).stream()
                .map(m -> GameJson.read(m.getPayload(), CharactersEngine.Item.class))
                .forEach(c -> names.putIfAbsent(c.name(), c.alternatives()));
        return names.entrySet().stream().map(e -> new Indexed(e.getKey(),
                Stream.concat(Stream.of(e.getKey()), e.getValue().stream()).map(NameMatcher::parts).toList())).toList();
    }
}
