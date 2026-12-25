package com.graso.anitrack.game.controller.dto;

import com.graso.anitrack.game.engine.CharacterAnswer;
import com.graso.anitrack.game.engine.Submission;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.UUID;

/** @param requestId lo genera el cliente; repetirlo devuelve el mismo resultado */
public record SubmitRequest(
        @NotNull UUID requestId,
        @NotNull Integer round,
        Integer animeId,
        @Size(max = 4) List<@Valid @NotNull CharacterAnswer> characters,
        Boolean clue
) {
    public Submission toSubmission() {
        return new Submission(animeId, characters, Boolean.TRUE.equals(clue));
    }
}
