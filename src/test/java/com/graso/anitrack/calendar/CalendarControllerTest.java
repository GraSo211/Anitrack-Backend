package com.graso.anitrack.calendar;

import com.graso.anitrack.publiclist.PublicDataException;
import com.graso.anitrack.config.GlobalExceptionHandler;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class CalendarControllerTest {

    private final CalendarService service = mock(CalendarService.class);
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new CalendarController(service))
            .setControllerAdvice(new GlobalExceptionHandler()).build();

    @Test
    void servesTheCalendar() throws Exception {
        when(service.buildFeed("gra-so_1")).thenReturn("進撃");
        mvc.perform(get("/api/v1/calendar/gra-so_1.ics"))
                .andExpect(status().isOk())
                .andExpect(content().contentType("text/calendar;charset=UTF-8"))
                .andExpect(content().bytes("進撃".getBytes(java.nio.charset.StandardCharsets.UTF_8)));
    }

    @Test
    void aCalendarClientThatAcceptsOnlyCalendarsGetsTheErrorStatus() throws Exception {
        when(service.buildFeed("graso")).thenThrow(new PublicDataException(HttpStatus.FORBIDDEN, "La lista es privada"));
        mvc.perform(get("/api/v1/calendar/graso.ics").accept("text/calendar")).andExpect(status().isForbidden());
    }

    @ParameterizedTest
    @ValueSource(strings = {"a", "@me", "nombre-demasiado-largo", "a%20b"})
    void rejectsInvalidUsernames(String username) throws Exception {
        mvc.perform(get(java.net.URI.create("/api/v1/calendar/" + username + ".ics"))).andExpect(status().isNotFound());
        verify(service, never()).buildFeed(any());
    }
}
