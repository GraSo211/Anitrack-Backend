package com.graso.anitrack.animelist;

import com.graso.anitrack.animelist.controller.AnimeListController;
import com.graso.anitrack.animelist.model.AnimeStatus;
import com.graso.anitrack.animelist.model.ListStatusUpdate;
import com.graso.anitrack.animelist.service.AnimeListService;
import com.graso.anitrack.config.GlobalExceptionHandler;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AnimeListControllerTest {

    private static final Cookie TOKEN = new Cookie("access_token", "t");

    private final AnimeListService service = mock(AnimeListService.class);
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new AnimeListController(service))
            .setControllerAdvice(new GlobalExceptionHandler())
            .build();

    @Test
    void updatePassesOnlyWhatCame() throws Exception {
        var update = new ListStatusUpdate(null, 8, null, null, null, null);
        when(service.updateListStatus("t", 5, update)).thenReturn(new AnimeStatus("completed", 8, 12, false, 2, "nota"));

        mvc.perform(patch("/api/v1/animeList/5/update").cookie(TOKEN)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"score\":8}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.score").value(8))
                .andExpect(jsonPath("$.timesRewatched").value(2))
                .andExpect(jsonPath("$.comments").value("nota"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{\"score\":11}", "{\"score\":-1}", "{\"numEpisodes\":-1}", "{\"timesRewatched\":-1}"})
    void rejectsInvalidUpdates(String body) throws Exception {
        mvc.perform(patch("/api/v1/animeList/5/update").cookie(TOKEN)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(service);
    }

    @Test
    void deleteReturns204() throws Exception {
        mvc.perform(delete("/api/v1/animeList/5").cookie(TOKEN)).andExpect(status().isNoContent());
        verify(service).deleteFromList("t", 5);
    }
}
