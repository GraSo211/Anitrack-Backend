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
    private final GameType type = GameType.OPENING;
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
                java.util.stream.IntStream.rangeClosed(1, 600)
                        .mapToObj(id -> GameFixtures.anime(id, id).franchiseId(franchises.getOrDefault(id, id)).build()).toList());
        selector = new RoundSelector(repository, new CatalogService(catalogRepository), RandomGenerator.getDefault());
    }

    /** El id es también el puesto de popularidad: 51-150 fácil, 151-300 medio, 301-600 difícil, 1-50 queda fuera. */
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
        material(101, APPROVED, DAY.minusDays(90));
        material(102, APPROVED, DAY.minusDays(89));
        material(103, PENDING, null);
        assertThat(only()).returns("101", SelectedRound::payload).returns(false, SelectedRound::automatic);
    }

    @Test
    void fallsBackToSafePendingAndMarksIt() {
        material(101, PENDING, null);
        material(102, PENDING, null);
        unsafe.add(101);
        assertThat(only()).returns("102", SelectedRound::payload).returns(true, SelectedRound::automatic);
    }

    @Test
    void onlyMissingRoundsAreAutomatic() {
        plan = GameRules.OPENING_ROUNDS.stream().map(d -> new MaterialProvider.RoundPlan(d, 1)).toList();
        material(101, APPROVED, null);
        material(160, APPROVED, null);
        material(161, APPROVED, null);
        material(360, PENDING, null);
        material(361, PENDING, null);
        assertThat(select(NONE)).extracting(SelectedRound::automatic).containsExactly(false, false, false, true, true);
    }

    @Test
    void reusesOldestApprovedWithoutSafePending() {
        material(101, APPROVED, DAY.minusDays(10));
        material(102, APPROVED, DAY.minusDays(40));
        assertThat(only().payload()).isEqualTo("102");
    }

    @Test
    void lastResortIsApprovedOfAnotherDifficulty() {
        material(200, APPROVED, null);
        assertThat(only()).returns("200", SelectedRound::payload).returns(EASY, SelectedRound::difficulty);
    }

    @Test
    void usesTheBestKnownAnimeOnlyWithoutAlternatives() {
        material(1, APPROVED, null);
        assertThat(only().payload()).isEqualTo("1");
        material(200, PENDING, DAY.minusDays(1));
        assertThat(only().payload()).isEqualTo("200");
    }

    @Test
    void repeatsPendingBeforeUsingAnotherDifficulty() {
        plan = List.of(new MaterialProvider.RoundPlan(HARD, 1));
        material(101, APPROVED, null);
        material(400, PENDING, DAY.minusDays(20));
        assertThat(only().payload()).isEqualTo("400");
    }

    @Test
    void exactSelectionDoesNotFillWithAnotherDifficulty() {
        plan = List.of(new MaterialProvider.RoundPlan(HARD, 1));
        material(101, APPROVED, null);
        assertThat(selector.selectExact(provider, DAY, NONE)).isEmpty();
        material(400, APPROVED, DAY.minusDays(20));
        assertThat(selector.selectExact(provider, DAY, NONE)).hasValueSatisfying(rounds ->
                assertThat(rounds).extracting(SelectedRound::payload).containsExactly("400"));
    }

    @Test
    void neverUsesDiscarded() {
        material(101, DISCARDED, null);
        assertThat(select(NONE)).isEmpty();
    }

    @Test
    void doesNotRepeatFranchises() {
        plan = List.of(new MaterialProvider.RoundPlan(EASY, 1), new MaterialProvider.RoundPlan(EASY, 1));
        franchises.put(102, 101);
        material(101, APPROVED, null);
        material(102, APPROVED, null);
        material(103, APPROVED, null);
        assertThat(select(NONE)).hasSize(2).extracting(SelectedRound::payload).contains("103");
        assertThat(select(Set.of(103))).isEmpty();
    }

    @Test
    void skipsMaterialWhoseFilesDoNotLoad() {
        material(101, APPROVED, null);
        material(102, PENDING, null);
        broken.add(101);
        assertThat(only().payload()).isEqualTo("102");
    }

    @Test
    void aRoundCanUseSeveralMaterials() {
        plan = List.of(new MaterialProvider.RoundPlan(EASY, 4));
        for (int id = 101; id <= 104; id++) material(id, APPROVED, null);
        assertThat(only().payload().split("\\+")).containsExactlyInAnyOrder("101", "102", "103", "104");
        assertThat(only().materials()).hasSize(4);
    }

    @Test
    void nothingAvailable() {
        assertThat(selector.select(provider, DAY, NONE)).isEmpty();
    }
}
