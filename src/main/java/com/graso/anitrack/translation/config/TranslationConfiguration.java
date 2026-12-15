package com.graso.anitrack.translation.config;

import com.graso.anitrack.translation.client.AzureTranslatorClient;
import com.graso.anitrack.translation.client.DeepLClient;
import com.graso.anitrack.translation.client.TranslationClient;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

@Configuration
public class TranslationConfiguration {

    /**
     * Azure si hay AZURE_TRANSLATOR_KEY; si no, DeepL. Sin ninguna clave la traducción queda
     * desactivada y se sirve la descripción en inglés.
     */
    @Bean
    @Primary
    public TranslationClient translationClient(AzureTranslatorClient azure, DeepLClient deepL) {
        return azure.isEnabled() ? azure : deepL;
    }

    /** Las llamadas al traductor corren acá para no bloquear el hilo del request más que un instante. */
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
