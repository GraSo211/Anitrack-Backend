package com.graso.anitrack.game;

import tools.jackson.databind.json.JsonMapper;

/** JSON de los datos que los juegos guardan en columnas de texto. */
public final class GameJson {

    private static final JsonMapper MAPPER = JsonMapper.builder().build();

    private GameJson() {
    }

    public static String write(Object value) {
        return MAPPER.writeValueAsString(value);
    }

    public static <T> T read(String json, Class<T> type) {
        return MAPPER.readValue(json, type);
    }
}
