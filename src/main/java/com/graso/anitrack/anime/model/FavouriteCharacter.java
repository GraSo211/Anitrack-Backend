package com.graso.anitrack.anime.model;

import java.util.List;

/** @param alternatives otros nombres con los que se lo conoce, incluido el original en japonés */
public record FavouriteCharacter(String name, List<String> alternatives, String image) {
}
