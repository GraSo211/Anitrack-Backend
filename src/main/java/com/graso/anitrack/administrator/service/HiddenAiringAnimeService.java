package com.graso.anitrack.administrator.service;

import com.graso.anitrack.administrator.controller.dto.HiddenAiringAnimeResponse;
import com.graso.anitrack.administrator.model.HiddenAiringAnime;
import com.graso.anitrack.administrator.repository.HiddenAiringAnimeRepository;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class HiddenAiringAnimeService {
    private final HiddenAiringAnimeRepository repository;

    public HiddenAiringAnimeService(HiddenAiringAnimeRepository repository) {
        this.repository = repository;
    }

    public Set<Integer> getHiddenIds() {
        return repository.findAll().stream()
                .map(HiddenAiringAnime::getAnilistId)
                .collect(Collectors.toSet());
    }

    public List<HiddenAiringAnimeResponse> list() {
        return repository.findAll().stream()
                .map(h -> new HiddenAiringAnimeResponse(h.getAnilistId(), h.getTitle(), h.getCreatedAt()))
                .toList();
    }

    public void add(int anilistId, String title) {
        if (repository.existsById(anilistId)) {
            return;
        }
        String normalized = title == null || title.isBlank() ? null : title.trim();
        repository.save(new HiddenAiringAnime(anilistId, normalized, LocalDateTime.now()));
    }

    public void remove(int anilistId) {
        repository.deleteById(anilistId);
    }
}
