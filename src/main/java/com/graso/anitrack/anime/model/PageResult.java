package com.graso.anitrack.anime.model;

import java.util.List;

public record PageResult<T>(List<T> items, int page, boolean hasNextPage, Integer total) {
}
