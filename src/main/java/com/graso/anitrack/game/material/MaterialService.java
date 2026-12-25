package com.graso.anitrack.game.material;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.graso.anitrack.game.catalog.CatalogService;
import com.graso.anitrack.game.model.*;
import com.graso.anitrack.game.repository.GameMaterialRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.*;
import java.util.random.RandomGenerator;
import java.util.stream.Collectors;

/** Banco de material: busca candidatos nuevos para los animes que todavía no tienen. */
@Service
@Slf4j
public class MaterialService {

    private final Map<GameType, MaterialProvider> providers;
    private final GameMaterialRepository repository;
    private final CatalogService catalog;
    private final RandomGenerator random;
    /** Animes sin material disponible: no se vuelve a preguntar por ellos en una semana. */
    private final Cache<String, Boolean> withoutMaterial = Caffeine.newBuilder().expireAfterWrite(Duration.ofDays(7)).build();

    public MaterialService(List<MaterialProvider> providers, GameMaterialRepository repository,
                           CatalogService catalog, RandomGenerator random) {
        this.providers = new EnumMap<>(providers.stream().collect(Collectors.toMap(MaterialProvider::type, p -> p)));
        this.repository = repository;
        this.catalog = catalog;
        this.random = random;
    }

    /** Vacío si el juego todavía no tiene de dónde sacar material. */
    public Optional<MaterialProvider> provider(GameType type) {
        return Optional.ofNullable(providers.get(type));
    }

    /** Intenta conseguir hasta {@code limit} candidatos, repartidos entre las dificultades del juego. */
    public int collect(GameType type, int limit, long pauseMs) {
        MaterialProvider provider = providers.get(type);
        if (provider == null) {
            return 0;
        }
        Set<Integer> known = repository.findByGameType(type).stream().map(GameMaterial::getAnilistId).collect(Collectors.toSet());
        // un Set normal porque la dificultad puede ser null ("cualquiera")
        Set<Difficulty> difficulties = new LinkedHashSet<>(provider.plan().stream().map(MaterialProvider.RoundPlan::difficulty).toList());
        int perDifficulty = Math.ceilDiv(limit, difficulties.size());
        int found = 0;
        for (Difficulty difficulty : difficulties) {
            List<CatalogAnime> candidates = new ArrayList<>(catalog.byDifficulty(difficulty).stream()
                    .filter(a -> !known.contains(a.getAnilistId()))
                    .filter(a -> withoutMaterial.getIfPresent(key(type, a)) == null)
                    .toList());
            Collections.shuffle(candidates, Random.from(random));
            for (CatalogAnime anime : candidates.stream().limit(perDifficulty).toList()) {
                if (collectOne(provider, anime)) {
                    found++;
                }
                if (pauseMs > 0 && !pause(pauseMs)) {
                    return found;
                }
            }
        }
        log.info("Material nuevo para {}: {}", type, found);
        return found;
    }

    private boolean collectOne(MaterialProvider provider, CatalogAnime anime) {
        try {
            Optional<String> payload = provider.findPayload(anime);
            if (payload.isEmpty()) {
                withoutMaterial.put(key(provider.type(), anime), true);
                return false;
            }
            repository.saveAndFlush(new GameMaterial(provider.type(), anime.getAnilistId(), provider.initialStatus(), payload.get()));
            return true;
        } catch (DataIntegrityViolationException e) {
            return false; // otra búsqueda simultánea ya lo guardó
        } catch (RuntimeException e) {
            log.warn("No se pudo buscar material de {} para el anime {}: {}", provider.type(), anime.getAnilistId(), e.getMessage());
            return false;
        }
    }

    private static String key(GameType type, CatalogAnime anime) {
        return type + ":" + anime.getAnilistId();
    }

    private static boolean pause(long millis) {
        try {
            Thread.sleep(millis);
            return true;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
    }
}
