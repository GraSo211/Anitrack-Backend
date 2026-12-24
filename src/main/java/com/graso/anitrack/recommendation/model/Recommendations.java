package com.graso.anitrack.recommendation.model;

import java.util.List;

public record Recommendations(int basedOn, List<Recommendation> recommendations) {
}
