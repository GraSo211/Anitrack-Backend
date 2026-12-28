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

    private static final int MIN_ON_DEMAND = 10;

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

    /** Lo justo para armar un reto ahora mismo, con algo de margen por si algún anime no tiene material. */
    public void collectForOneDay(GameType type) {
        provider(type).ifPresent(p -> collect(type, Math.max(MIN_ON_DEMAND, materialsPerDay(p) * 5 / 4), 0));
    }

    private static int materialsPerDay(MaterialProvider provider) {
        return provider.plan().stream().mapToInt(MaterialProvider.RoundPlan::materials).sum();
    }

    /** Intenta conseguir material de hasta {@code limit} animes, repartidos entre las dificultades según cuánto se usa cada una. */
    public int collect(GameType type, int limit, long pauseMs) {
        MaterialProvider provider = providers.get(type);
        if (provider == null) {
            return 0;
        }
        Set<Integer> known = repository.findByGameType(type).stream().map(GameMaterial::getAnilistId).collect(Collectors.toSet());
        // un mapa normal porque la dificultad puede ser null ("cualquiera")
        Map<Difficulty, Integer> perDay = new LinkedHashMap<>();
        provider.plan().forEach(p -> perDay.merge(p.difficulty(), p.materials(), Integer::sum));
        int total = materialsPerDay(provider);
        int found = 0;
        for (Difficulty difficulty : perDay.keySet()) {
            int share = Math.ceilDiv(limit * perDay.get(difficulty), total);
            List<CatalogAnime> candidates = new ArrayList<>(catalog.byDifficulty(type, difficulty).stream()
                    .filter(a -> !known.contains(a.getAnilistId()))
                    .filter(a -> withoutMaterial.getIfPresent(key(type, a)) == null)
                    .toList());
            Collections.shuffle(candidates, Random.from(random));
            for (CatalogAnime anime : candidates.stream().limit(share).toList()) {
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

    /** Vuelve a buscar el material guardado antes de un cambio del juego. Conserva su revisión y cuándo se usó. */
    public int refreshOutdated(GameType type, long pauseMs) {
        MaterialProvider provider = providers.get(type);
        if (provider == null) {
            return 0;
        }
        int refreshed = 0;
        for (GameMaterial material : repository.findByGameTypeAndStatusNot(type, MaterialStatus.DISCARDED)) {
            Optional<CatalogAnime> anime = catalog.find(material.getAnilistId());
            if (anime.isEmpty() || !provider.isOutdated(material.getPayload())) {
                continue;
            }
            if (refreshOne(provider, anime.get(), material.getId())) {
                refreshed++;
            }
            if (pauseMs > 0 && !pause(pauseMs)) {
                break;
            }
        }
        if (refreshed > 0) {
            log.info("Material actualizado para {}: {}", type, refreshed);
        }
        return refreshed;
    }

    private boolean refreshOne(MaterialProvider provider, CatalogAnime anime, UUID id) {
        try {
            Optional<String> payload = provider.findPayload(anime);
            // se lee de nuevo: pudo revisarse mientras se buscaba
            Optional<GameMaterial> material = payload.flatMap(p -> repository.findById(id));
            material.ifPresent(m -> {
                m.replacePayload(payload.get());
                repository.save(m);
            });
            return material.isPresent();
        } catch (RuntimeException e) {
            log.warn("No se pudo actualizar el material de {} para el anime {}: {}", provider.type(), anime.getAnilistId(), e.getMessage());
            return false;
        }
    }

    private boolean collectOne(MaterialProvider provider, CatalogAnime anime) {
        try {
            List<String> payloads = provider.findPayloads(anime);
            if (payloads.isEmpty()) {
                withoutMaterial.put(key(provider.type(), anime), true);
                return false;
            }
            List<GameMaterial> materials = new ArrayList<>();
            for (String payload : payloads) {
                materials.add(new GameMaterial(provider.type(), anime.getAnilistId(), materials.size(), provider.initialStatus(), payload));
            }
            repository.saveAllAndFlush(materials);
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
