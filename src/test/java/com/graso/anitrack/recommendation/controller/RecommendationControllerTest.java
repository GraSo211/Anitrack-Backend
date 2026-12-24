package com.graso.anitrack.recommendation.controller;

import com.graso.anitrack.anime.model.AnimeCard;
import com.graso.anitrack.anime.model.MediaTitle;
import com.graso.anitrack.recommendation.model.Recommendation;
import com.graso.anitrack.recommendation.model.Recommendations;
import com.graso.anitrack.recommendation.service.RecommendationService;
import jakarta.servlet.http.Cookie;
import jakarta.validation.ConstraintViolationException;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.validation.beanvalidation.MethodValidationPostProcessor;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class RecommendationControllerTest {

    private final RecommendationService service = mock(RecommendationService.class);

    @Test
    void defaultsCantTo20AndFollowsTheJsonContract() throws Exception {
        var card = new AnimeCard(205, 205, new MediaTitle("Samurai Champloo", null), null, "TV", 84,
                List.of("Action"), null, null);
        when(service.getRecommendations("t", 20))
                .thenReturn(new Recommendations(12, List.of(new Recommendation(card, List.of("A", "B")))));
        MockMvc mockMvc = MockMvcBuilders.standaloneSetup(new RecommendationController(service)).build();

        mockMvc.perform(get("/api/v1/recommendations").cookie(new Cookie("access_token", "t")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.basedOn").value(12))
                .andExpect(jsonPath("$.recommendations[0].anime.id").value(205))
                .andExpect(jsonPath("$.recommendations[0].anime.idMal").value(205))
                .andExpect(jsonPath("$.recommendations[0].anime.title.romaji").value("Samurai Champloo"))
                .andExpect(jsonPath("$.recommendations[0].becauseOf[1]").value("B"));
    }

    @Test
    void rejectsCantOutOfRange() {
        try (var context = new AnnotationConfigApplicationContext()) {
            context.registerBean(MethodValidationPostProcessor.class);
            context.registerBean(RecommendationController.class, () -> new RecommendationController(service));
            context.refresh();
            var controller = context.getBean(RecommendationController.class);

            assertThatThrownBy(() -> controller.getRecommendations("t", 0))
                    .isInstanceOf(ConstraintViolationException.class);
            assertThatThrownBy(() -> controller.getRecommendations("t", 51))
                    .isInstanceOf(ConstraintViolationException.class);
            verifyNoInteractions(service);
        }
    }
}
