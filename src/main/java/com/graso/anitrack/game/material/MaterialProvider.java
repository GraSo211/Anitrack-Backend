package com.graso.anitrack.game.material;

import com.graso.anitrack.game.model.*;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** De dónde sale el material de un juego y cómo se arma con él una ronda. */
public interface MaterialProvider {

    /** @param difficulty {@code null}: cualquiera de los animes que pueden salir en un reto */
    record RoundPlan(Difficulty difficulty, int materials) {
    }

    /** Lo que ve el admin para decidir. */
    record Preview(String label, List<UUID> images, UUID audio) {
    }

    GameType type();

    MaterialStatus initialStatus();

    /** Busca material para ese anime; vacío si no lo hay. Puede usar la red. */
    Optional<String> findPayload(CatalogAnime anime);

    /** Todo el material distinto que ofrece ese anime. */
    default List<String> findPayloads(CatalogAnime anime) {
        return findPayload(anime).stream().toList();
    }

    /** Si se guardó antes de un cambio del juego y hay que volver a buscarlo. */
    default boolean isOutdated(String payload) {
        return false;
    }

    /** Si se puede usar sin que nadie lo haya revisado. */
    boolean safeForAutomatic(String payload);

    /** Si sus archivos cargan en este momento. */
    boolean isUsable(String payload);

    Preview preview(String payload);

    List<RoundPlan> plan();

    String roundPayload(List<GameMaterial> materials);
}
