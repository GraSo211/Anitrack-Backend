package com.graso.anitrack.profile;

import com.graso.anitrack.profile.PublicProfileService.ProfileView;
import com.graso.anitrack.profile.PublicProfileService.Settings;
import com.graso.anitrack.publiclist.PublicDataException;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "Profiles", description = "Perfiles que sus dueños eligieron compartir")
@RequiredArgsConstructor
public class PublicProfileController {

    public record ShareRequest(@NotNull Boolean showGames, @Size(max = 6) List<@NotNull @Positive Integer> favorites) {
    }

    private final PublicProfileService service;

    @GetMapping("/profiles/{username}")
    public ProfileView profile(@PathVariable String username) {
        return service.find(username);
    }

    @GetMapping("/profile")
    public Settings settings(@CookieValue("access_token") String token) {
        return service.settings(token);
    }

    @PutMapping("/profile")
    public Settings share(@CookieValue("access_token") String token, @Valid @RequestBody ShareRequest request) {
        return service.share(token, request.showGames(), request.favorites());
    }

    @DeleteMapping("/profile")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void hide(@CookieValue("access_token") String token) {
        service.hide(token);
    }

    @ExceptionHandler(PublicDataException.class)
    public ResponseEntity<Map<String, String>> handlePublicDataError(PublicDataException e) {
        return ResponseEntity.status(e.getStatus()).body(Map.of("error", e.getMessage()));
    }
}
