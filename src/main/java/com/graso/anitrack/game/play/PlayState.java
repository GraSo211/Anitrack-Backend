package com.graso.anitrack.game.play;

import com.graso.anitrack.game.GameJson;
import com.graso.anitrack.game.engine.RoundState;

import java.util.ArrayList;
import java.util.List;

/** Avance de todas las rondas empezadas de una partida. */
record PlayState(List<RoundState> rounds) {

    static PlayState parse(String json) {
        return json == null ? new PlayState(List.of()) : GameJson.read(json, PlayState.class);
    }

    RoundState round(int position) {
        return position < rounds.size() ? rounds.get(position) : RoundState.initial();
    }

    PlayState with(int position, RoundState state) {
        List<RoundState> next = new ArrayList<>(rounds);
        while (next.size() <= position) {
            next.add(RoundState.initial());
        }
        next.set(position, state);
        return new PlayState(next);
    }

    String toJson() {
        return GameJson.write(this);
    }
}
