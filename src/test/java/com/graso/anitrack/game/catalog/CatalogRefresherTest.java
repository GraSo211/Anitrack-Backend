package com.graso.anitrack.game.catalog;

import com.graso.anitrack.anime.client.anilist.AniListClient;
import com.graso.anitrack.anime.model.CatalogEntry;
import com.graso.anitrack.game.GameFixtures;
import com.graso.anitrack.game.repository.CatalogAnimeRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.when;

@SpringBootTest(properties = {"anitrack.games.catalog-pages=2", "anitrack.games.catalog-sleep-ms=0"})
class CatalogRefresherTest {

    @Autowired CatalogRefresher refresher;
    @Autowired CatalogAnimeRepository repository;
    @Autowired CatalogService service;
    @MockitoBean AniListClient aniListClient;

    @BeforeEach
    void previousCatalog() {
        repository.deleteAll();
        repository.save(GameFixtures.anime(777, 1).build());
        service.invalidate();
    }

    private static CatalogEntry entry(int id, boolean sequel, Integer... related) {
        return new CatalogEntry(id, id, "R" + id, null, List.of(), List.of("Action"), List.of(), 2020, 12, 80,
                "FALL", "TV", "MANGA", "MAPPA", sequel, List.of(related));
    }

    @Test
    void keepsPreviousCatalogWhenAPageFails() {
        when(aniListClient.findCatalogPage(1)).thenReturn(List.of(entry(1, false)));
        when(aniListClient.findCatalogPage(2)).thenThrow(new IllegalStateException("caído"));

        assertThatThrownBy(refresher::refresh).hasMessage("caído");
        assertThat(repository.findAll()).extracting("anilistId").containsExactly(777);
    }

    @Test
    void keepsPreviousCatalogWhenAPageIsEmpty() {
        when(aniListClient.findCatalogPage(anyInt())).thenReturn(List.of());

        assertThatThrownBy(refresher::refresh).isInstanceOf(IllegalStateException.class);
        assertThat(repository.count()).isEqualTo(1);
    }

    @Test
    void replacesCatalogWithRanksAndFranchises() {
        when(aniListClient.findCatalogPage(1)).thenReturn(List.of(entry(20, true, 10), entry(10, false, 20)));
        when(aniListClient.findCatalogPage(2)).thenReturn(List.of(entry(10, false, 20), entry(30, false)));

        refresher.refresh();

        assertThat(repository.count()).isEqualTo(3);
        assertThat(service.find(777)).isEmpty();
        assertThat(service.find(20).orElseThrow().getPopularityRank()).isEqualTo(1);
        assertThat(service.find(20).orElseThrow().getFranchiseId()).isEqualTo(10);
        assertThat(service.find(20).orElseThrow().isSequel()).isTrue();
        assertThat(service.find(30).orElseThrow().getPopularityRank()).isEqualTo(3);
        assertThat(service.find(30).orElseThrow().getGenres()).containsExactly("Action");
    }
}
