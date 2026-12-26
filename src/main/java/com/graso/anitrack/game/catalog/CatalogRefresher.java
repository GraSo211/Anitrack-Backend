package com.graso.anitrack.game.catalog;

import com.graso.anitrack.anime.client.anilist.AniListClient;
import com.graso.anitrack.anime.model.CatalogEntry;
import com.graso.anitrack.game.model.CatalogAnime;
import com.graso.anitrack.game.repository.CatalogAnimeRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.*;

/** Descarga el catálogo completo y lo reemplaza de una vez: si algo falla, queda el anterior. */
@Component
@Slf4j
@RequiredArgsConstructor
public class CatalogRefresher {

    private static final int PAGE_ATTEMPTS = 3;

    private final AniListClient aniListClient;
    private final GameSeed seed;
    private final CatalogAnimeRepository repository;
    private final CatalogService catalogService;
    private final TransactionTemplate transactionTemplate;

    @Value("${anitrack.games.catalog-pages:20}")
    private int pages;
    @Value("${anitrack.games.catalog-sleep-ms:1500}")
    private long sleepMs;

    public boolean isEmpty() {
        return repository.count() == 0;
    }

    /** Primer arranque: usa los datos incluidos en el programa, sin depender de la red. */
    public synchronized void loadSeed() {
        replaceWith(seed.catalog());
    }

    public synchronized void refresh() {
        Map<Integer, CatalogEntry> entries = new LinkedHashMap<>();
        for (int page = 1; page <= pages; page++) {
            if (page > 1) {
                pause();
            }
            List<CatalogEntry> found = findPage(page);
            if (found.isEmpty()) {
                throw new IllegalStateException("AniList devolvió vacía la página " + page + " del catálogo");
            }
            // la popularidad puede cambiar mientras se pagina y repetir animes
            found.forEach(entry -> entries.putIfAbsent(entry.id(), entry));
        }

        Map<Integer, List<Integer>> links = new HashMap<>();
        entries.values().forEach(e -> links.put(e.id(), e.relatedIds()));
        Map<Integer, Integer> franchises = FranchiseResolver.resolve(links);

        List<CatalogAnime> animes = new ArrayList<>();
        for (CatalogEntry entry : entries.values()) {
            animes.add(toAnime(entry, animes.size() + 1, franchises.get(entry.id())));
        }
        replaceWith(animes);
    }

    private void replaceWith(List<CatalogAnime> animes) {
        transactionTemplate.executeWithoutResult(status -> {
            repository.deleteAllInBatch();
            repository.saveAll(animes);
        });
        catalogService.invalidate();
        log.info("Catálogo de juegos actualizado: {} animes", animes.size());
    }

    /** Una falla pasajera no debe tirar abajo la carga entera. */
    private List<CatalogEntry> findPage(int page) {
        for (int attempt = 1; ; attempt++) {
            try {
                return aniListClient.findCatalogPage(page);
            } catch (RuntimeException e) {
                if (attempt == PAGE_ATTEMPTS) {
                    throw e;
                }
                log.warn("Falló la página {} del catálogo, se reintenta: {}", page, e.getMessage());
                pause();
            }
        }
    }

    private static CatalogAnime toAnime(CatalogEntry e, int rank, int franchiseId) {
        return CatalogAnime.builder()
                .anilistId(e.id()).malId(e.malId()).romaji(e.romaji()).english(e.english())
                .synonyms(e.synonyms()).genres(e.genres()).tags(e.tags())
                .year(e.year()).episodes(e.episodes()).score(e.score())
                .season(e.season()).format(e.format()).source(e.source()).studio(e.studio())
                .popularityRank(rank).franchiseId(franchiseId).sequel(e.sequel())
                .build();
    }

    private void pause() {
        try {
            Thread.sleep(sleepMs);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Actualización del catálogo interrumpida", e);
        }
    }
}
