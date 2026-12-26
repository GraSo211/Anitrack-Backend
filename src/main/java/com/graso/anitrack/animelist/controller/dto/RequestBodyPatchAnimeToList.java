package com.graso.anitrack.animelist.controller.dto;

import com.graso.anitrack.animelist.model.ListStatusUpdate;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

import java.util.Objects;
import java.util.stream.Stream;

public record RequestBodyPatchAnimeToList(
        String status,
        @Min(0) @Max(10) Integer score,
        @Min(0) Integer numEpisodes,
        Boolean rewatching,
        @Min(0) Integer timesRewatched,
        String comments
) {
    public ListStatusUpdate toUpdate() {
        if (Stream.of(status, score, numEpisodes, rewatching, timesRewatched, comments).allMatch(Objects::isNull)) {
            throw new IllegalArgumentException("No hay cambios para guardar");
        }
        return new ListStatusUpdate(status, score, numEpisodes, rewatching, timesRewatched, comments);
    }
}
