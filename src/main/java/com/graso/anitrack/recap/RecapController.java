package com.graso.anitrack.recap;

import com.graso.anitrack.publiclist.PublicDataException;
import com.graso.anitrack.recap.RecapMusicService.Track;
import com.graso.anitrack.recap.RecapService.RecapView;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/recap")
@Tag(name = "Recap", description = "Resumen del año de la cuenta que lo pide")
@RequiredArgsConstructor
public class RecapController {

    public record ConfirmRequest(@NotNull @Size(max = 20000) List<@NotNull @Positive Integer> animeIds) {
    }

    private final RecapService service;
    private final RecapMusicService musicService;

    @GetMapping("/{year}")
    public RecapView recap(@CookieValue("access_token") String token, @PathVariable int year) {
        return service.find(token, year);
    }

    @PutMapping("/{year}")
    public RecapView confirm(@CookieValue("access_token") String token, @PathVariable int year,
                             @Valid @RequestBody ConfirmRequest request) {
        return service.confirm(token, year, request.animeIds());
    }

    /** @param ids de AniList */
    @GetMapping("/music")
    public List<Track> music(@CookieValue("access_token") String token, @RequestParam @Size(min = 1, max = 12) List<@NotNull @Positive Integer> ids) {
        return musicService.find(token, ids);
    }

    @ExceptionHandler(PublicDataException.class)
    public ResponseEntity<Map<String, String>> handlePublicDataError(PublicDataException e) {
        return ResponseEntity.status(e.getStatus()).body(Map.of("error", e.getMessage()));
    }
}
