package com.graso.anitrack.game;

import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;
import java.util.random.RandomGenerator;

@Configuration
public class GamesConfiguration {

    @Bean
    @ConditionalOnMissingBean
    Clock gamesSystemClock() {
        return Clock.systemUTC();
    }

    @Bean
    RandomGenerator gamesRandom() {
        return RandomGenerator.of("L64X128MixRandom");
    }
}
