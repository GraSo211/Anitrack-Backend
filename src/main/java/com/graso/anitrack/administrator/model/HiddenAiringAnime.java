package com.graso.anitrack.administrator.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;

import java.time.LocalDateTime;

@Getter
@Entity
@Table(name = "hidden_airing_anime")
public class HiddenAiringAnime {

    @Id
    @Column(name = "anilist_id")
    private int anilistId;

    @Column(name = "title", length = 255)
    private String title;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    protected HiddenAiringAnime() {
    }

    public HiddenAiringAnime(int anilistId, String title, LocalDateTime createdAt) {
        this.anilistId = anilistId;
        this.title = title;
        this.createdAt = createdAt;
    }
}
