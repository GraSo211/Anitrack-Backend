package com.graso.anitrack.translation.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

@Configuration
public class TranslationConfiguration {

    /** Las llamadas a DeepL corren acá para no bloquear el hilo del request más que un instante. */
    @Bean(name = "translationExecutor")
    public ThreadPoolTaskExecutor translationExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(2);
        executor.setMaxPoolSize(2);
        executor.setQueueCapacity(50);
        executor.setThreadNamePrefix("translate-");
        return executor;
    }
}
