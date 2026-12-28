package com.graso.anitrack.game.challenge;

import com.graso.anitrack.game.GameFixtures;
import com.graso.anitrack.game.catalog.CatalogService;
import com.graso.anitrack.game.material.MaterialProvider;
import com.graso.anitrack.game.model.*;
import com.graso.anitrack.game.repository.CatalogAnimeRepository;
import com.graso.anitrack.game.repository.GameMaterialRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.*;
import java.util.random.RandomGenerator;

import static com.graso.anitrack.game.model.Difficulty.*;
import static com.graso.anitrack.game.model.MaterialStatus.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class RoundSelectorTest {

    private static final LocalDate DAY = LocalDate.of(2026, 12, 25);
    private static final Set<Integer> NONE = Set.of();

    private final List<GameMaterial> bank = new ArrayList<>();
    private final Set<Integer> unsafe = new HashSet<>();
    private final Set<Integer> broken = new HashSet<>();
    private final Map<Integer, Integer> franchises = new HashMap<>();
    private List<MaterialProvider.RoundPlan> plan = List.of(new MaterialProvider.RoundPlan(EASY, 1));
    private GameType type = GameType.OPENING;
    private RoundSelector selector;

    private final MaterialProvider provider = new MaterialProvider() {
        public GameType type() { return type; }
        public MaterialStatus initialStatus() { return PENDING; }
        public Optional<String> findPayload(CatalogAnime anime) { return Optional.empty(); }
        public boolean safeForAutomatic(String payload) { return !unsafe.contains(Integer.valueOf(payload)); }
        public boolean isUsable(String payload) { return !broken.contains(Integer.valueOf(payload)); }
        public Preview preview(String payload) { return new Preview(null, List.of(), null); }
        public List<RoundPlan> plan() { return plan; }
        public String roundPayload(List<GameMaterial> materials) {
            return String.join("+", materials.stream().map(GameMaterial::getPayload).toList());
        }
    };

    @BeforeEach
    void setUp() {
        GameMaterialRepository repository = mock(GameMaterialRepository.class);
        when(repository.findByGameTypeAndStatusNot(any(), any())).thenAnswer(i ->
                bank.stream().filter(m -> m.getStatus() != i.getArgument(1)).toList());
        CatalogAnimeRepository catalogRepository = mock(CatalogAnimeRepository.class);
        when(catalogRepository.findAllByOrderByPopularityRankAsc()).thenAnswer(i ->
                java.util.stream.IntStream.rangeClosed(1, 300)
                        .mapToObj(id -> GameFixtures.anime(id, id).franchiseId(franchises.getOrDefault(id, id)).build()).toList());
        selector = new RoundSelector(repository, new CatalogService(catalogRepository), RandomGenerator.getDefault());
    }

    /** El id es también el puesto de popularidad: 1-50 fácil, 51-150 medio, 151-300 difícil. */
    private void material(int id, MaterialStatus status, LocalDate lastUsed) {
        GameMaterial material = new GameMaterial(type, id, status, String.valueOf(id));
        if (lastUsed != null) {
            material.markUsed(lastUsed);
        }
        bank.add(material);
    }

    private List<SelectedRound> select(Set<Integer> usedFranchises) {
        return selector.select(provider, DAY, usedFranchises).orElse(List.of());
    }

    private SelectedRound only() {
        List<SelectedRound> rounds = select(NONE);
        assertThat(rounds).hasSize(1);
        return rounds.get(0);
    }

    @Test
    void prefersApprovedNotUsedInNinetyDays() {
        material(1, APPROVED, DAY.minusDays(90));
        material(2, APPROVED, DAY.minusDays(89));
        material(3, PENDING, null);
        assertThat(only()).returns("1", SelectedRound::payload).returns(false, SelectedRound::automatic);
    }

    @Test
    void fallsBackToSafePendingAndMarksIt() {
        material(1, PENDING, null);
        material(2, PENDING, null);
        unsafe.add(1);
        assertThat(only()).returns("2", SelectedRound::payload).returns(true, SelectedRound::automatic);
    }

    @Test
    void onlyMissingRoundsAreAutomatic() {
        plan = GameRules.LEVEL_ROUNDS.stream().map(d -> new MaterialProvider.RoundPlan(d, 1)).toList();
        material(1, APPROVED, null);
        material(2, APPROVED, null);
        material(60, APPROVED, null);
        material(61, PENDING, null);
        material(160, PENDING, null);
        assertThat(select(NONE)).extracting(SelectedRound::automatic).containsExactly(false, false, false, true, true);
    }

    @Test
    void reusesOldestApprovedWithoutSafePending() {
        material(1, APPROVED, DAY.minusDays(10));
        material(2, APPROVED, DAY.minusDays(40));
        assertThat(only().payload()).isEqualTo("2");
    }

    @Test
    void lastResortIsApprovedOfAnotherDifficulty() {
        material(200, APPROVED, null);
        assertThat(only()).returns("200", SelectedRound::payload).returns(EASY, SelectedRound::difficulty);
    }

    @Test
    void scenesUseTheBestKnownAnimeOnlyWithoutAlternatives() {
        type = GameType.SCENE;
        material(1, APPROVED, null);
        assertThat(only().payload()).isEqualTo("1");
        material(200, PENDING, DAY.minusDays(1));
        assertThat(only().payload()).isEqualTo("200");
    }

    @Test
    void neverUsesDiscarded() {
        material(1, DISCARDED, null);
        assertThat(select(NONE)).isEmpty();
    }

    @Test
    void doesNotRepeatFranchises() {
        plan = List.of(new MaterialProvider.RoundPlan(EASY, 1), new MaterialProvider.RoundPlan(EASY, 1));
        franchises.put(2, 1);
        material(1, APPROVED, null);
        material(2, APPROVED, null);
        material(3, APPROVED, null);
        assertThat(select(NONE)).hasSize(2).extracting(SelectedRound::payload).contains("3");
        assertThat(select(Set.of(3))).isEmpty();
    }

    @Test
    void skipsMaterialWhoseFilesDoNotLoad() {
        material(1, APPROVED, null);
        material(2, PENDING, null);
        broken.add(1);
        assertThat(only().payload()).isEqualTo("2");
    }

    @Test
    void aRoundCanUseSeveralMaterials() {
        plan = List.of(new MaterialProvider.RoundPlan(EASY, 4));
        for (int id = 1; id <= 4; id++) material(id, APPROVED, null);
        assertThat(only().payload().split("\\+")).containsExactlyInAnyOrder("1", "2", "3", "4");
        assertThat(only().materials()).hasSize(4);
    }

    @Test
    void nothingAvailable() {
        assertThat(selector.select(provider, DAY, NONE)).isEmpty();
    }
}
