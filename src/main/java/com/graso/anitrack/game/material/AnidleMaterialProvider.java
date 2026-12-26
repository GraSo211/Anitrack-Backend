package com.graso.anitrack.game.material;

import com.graso.anitrack.game.GameJson;
import com.graso.anitrack.game.engine.AnidleEngine;
import com.graso.anitrack.game.model.*;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;

@Component
public class AnidleMaterialProvider implements MaterialProvider {

    @Override
    public GameType type() {
        return GameType.ANIDLE;
    }

    @Override
    public MaterialStatus initialStatus() {
        return MaterialStatus.APPROVED;
    }

    @Override
    public Optional<String> findPayload(CatalogAnime anime) {
        return anime.isSequel() ? Optional.empty()
                : Optional.of(GameJson.write(new AnidleEngine.Payload(anime.getAnilistId())));
    }

    @Override
    public boolean safeForAutomatic(String payload) {
        return true;
    }

    @Override
    public boolean isUsable(String payload) {
        return true;
    }

    @Override
    public Preview preview(String payload) {
        return new Preview(null, List.of(), null);
    }

    @Override
    public List<RoundPlan> plan() {
        return List.of(new RoundPlan(null, 1));
    }

    @Override
    public String roundPayload(List<GameMaterial> materials) {
        return materials.get(0).getPayload();
    }
}
