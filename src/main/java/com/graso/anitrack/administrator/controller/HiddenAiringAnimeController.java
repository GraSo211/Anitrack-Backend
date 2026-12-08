package com.graso.anitrack.administrator.controller;

import com.graso.anitrack.administrator.controller.dto.HiddenAiringAnimeRequest;
import com.graso.anitrack.administrator.controller.dto.HiddenAiringAnimeResponse;
import com.graso.anitrack.administrator.service.AdminUserService;
import com.graso.anitrack.administrator.service.HiddenAiringAnimeService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/admin/hidden-airing")
public class HiddenAiringAnimeController {

    private final AdminUserService adminUserService;
    private final HiddenAiringAnimeService hiddenAiringAnimeService;

    public HiddenAiringAnimeController(AdminUserService adminUserService,
                                       HiddenAiringAnimeService hiddenAiringAnimeService) {
        this.adminUserService = adminUserService;
        this.hiddenAiringAnimeService = hiddenAiringAnimeService;
    }

    @GetMapping
    public ResponseEntity<List<HiddenAiringAnimeResponse>> list(@CookieValue("access_token") String token) {
        adminUserService.requireAdmin(token);
        return ResponseEntity.ok(hiddenAiringAnimeService.list());
    }

    @PostMapping
    public ResponseEntity<Void> add(@CookieValue("access_token") String token,
                                    @Valid @RequestBody HiddenAiringAnimeRequest request) {
        adminUserService.requireAdmin(token);
        hiddenAiringAnimeService.add(request.anilistId(), request.title());
        return new ResponseEntity<>(HttpStatus.CREATED);
    }

    @DeleteMapping("/{anilistId}")
    public ResponseEntity<Void> remove(@CookieValue("access_token") String token,
                                       @PathVariable("anilistId") int anilistId) {
        adminUserService.requireAdmin(token);
        hiddenAiringAnimeService.remove(anilistId);
        return new ResponseEntity<>(HttpStatus.NO_CONTENT);
    }
}
