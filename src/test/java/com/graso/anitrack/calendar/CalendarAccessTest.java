package com.graso.anitrack.calendar;

import com.graso.anitrack.anime.model.AiringSchedule;
import com.graso.anitrack.anime.model.AnimeReleasing;
import com.graso.anitrack.anime.model.MediaTitle;
import com.graso.anitrack.anime.service.AnimeService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.head;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Contexto real: una app de calendario entra sin cookies y no consulta MyAnimeList cada vez. */
@SpringBootTest
class CalendarAccessTest {

    @Autowired private WebApplicationContext context;
    @MockitoBean private AnimeService animeService;
    @MockitoBean(name = "myAnimeListWebClientSecondVersion") private WebClient myAnimeList;

    private final AtomicInteger calls = new AtomicInteger();
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        WebClient mal = WebClient.builder().baseUrl("https://mal.test").exchangeFunction(request -> {
            calls.incrementAndGet();
            return Mono.just(ClientResponse.create(HttpStatus.OK).header(HttpHeaders.CONTENT_TYPE, "application/json")
                    .body("{\"data\":[{\"node\":{\"id\":20}}]}").build());
        }).build();
        when(myAnimeList.get()).thenAnswer(call -> mal.get());
        when(animeService.getReleasingAnimes()).thenReturn(List.of(new AnimeReleasing(1, 20,
                new MediaTitle("Naruto", null), null, new AiringSchedule(9, 1798470000, 0, 5, 1))));
    }

    @Test
    void isPublicAndCachesTheListIgnoringCase() throws Exception {
        mvc.perform(get("/api/v1/calendar/Graso.ics")).andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("SUMMARY:Naruto")));
        mvc.perform(head("/api/v1/calendar/graso.ics")).andExpect(status().isOk());
        assertThat(calls).hasValue(1);
    }
}
