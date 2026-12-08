package com.graso.anitrack.translation.repository;

import com.graso.anitrack.translation.model.DescriptionTranslation;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DescriptionTranslationRepository extends JpaRepository<DescriptionTranslation, Integer> {
}
