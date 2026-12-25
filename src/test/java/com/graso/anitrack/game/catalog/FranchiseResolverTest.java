package com.graso.anitrack.game.catalog;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class FranchiseResolverTest {

    @Test
    void connectsChains() {
        var links = Map.of(1, List.of(2), 2, List.of(3), 9, List.<Integer>of());

        assertThat(FranchiseResolver.resolve(links)).containsAllEntriesOf(Map.of(1, 1, 2, 1, 3, 1, 9, 9));
    }
}
