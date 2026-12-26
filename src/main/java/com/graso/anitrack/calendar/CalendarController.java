package com.graso.anitrack.calendar;

import com.graso.anitrack.publiclist.PublicDataException;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.nio.charset.StandardCharsets;
import java.util.regex.Pattern;

@RestController
@RequestMapping("/api/v1/calendar")
@Tag(name = "Calendar", description = "Calendario de episodios para suscribirse")
@RequiredArgsConstructor
public class CalendarController {

    private static final MediaType CALENDAR = new MediaType("text", "calendar", StandardCharsets.UTF_8);

    /** Lo que MyAnimeList acepta como nombre de usuario. */
    private static final Pattern USERNAME = Pattern.compile("[A-Za-z0-9_-]{2,16}");

    private final CalendarService calendarService;

    @GetMapping("/{username}.ics")
    public ResponseEntity<byte[]> getCalendar(@PathVariable String username) {
        if (!USERNAME.matcher(username).matches()) {
            throw new PublicDataException(HttpStatus.NOT_FOUND, "Usuario inválido");
        }
        return ResponseEntity.ok().contentType(CALENDAR)
                .body(calendarService.buildFeed(username).getBytes(StandardCharsets.UTF_8));
    }

    /** Sin cuerpo: quien pide un calendario no acepta JSON. */
    @ExceptionHandler(PublicDataException.class)
    public ResponseEntity<Void> handlePublicDataError(PublicDataException e) {
        return ResponseEntity.status(e.getStatus()).build();
    }
}
