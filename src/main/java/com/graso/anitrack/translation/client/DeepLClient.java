package com.graso.anitrack.translation.client;

import com.graso.anitrack.translation.client.dto.DeepLTranslateRequest;
import com.graso.anitrack.translation.client.dto.DeepLTranslateResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;

import java.time.Duration;
import java.util.List;

@Component
public class DeepLClient {

    private static final Duration TIMEOUT = Duration.ofSeconds(5);

    private final WebClient deepLWebClient;
    private final boolean enabled;
    private final String targetLang;

    public DeepLClient(WebClient deepLWebClient,
                       @Value("${deepl.api-key:}") String apiKey,
                       @Value("${deepl.target-lang:ES}") String targetLang) {
        this.deepLWebClient = deepLWebClient;
        this.enabled = apiKey != null && !apiKey.isBlank();
        this.targetLang = targetLang;
    }

    /** Sin DEEPL_API_KEY la traducción queda desactivada y se sirve el texto original. */
    public boolean isEnabled() {
        return enabled;
    }

    public String getTargetLang() {
        return targetLang;
    }

    /**
     * Traduce HTML de inglés al idioma destino. DeepL respeta las etiquetas con tag_handling=html.
     *
     * @throws org.springframework.web.reactive.function.client.WebClientResponseException si DeepL responde con error
     *         (456 = cuota mensual agotada, 429 = demasiadas peticiones, 403 = clave inválida)
     */
    public String translateHtml(String html) {
        DeepLTranslateRequest body = new DeepLTranslateRequest(List.of(html), "EN", targetLang, "html");

        DeepLTranslateResponse response = deepLWebClient
                .post()
                .uri("/v2/translate")
                .bodyValue(body)
                .retrieve()
                .bodyToMono(DeepLTranslateResponse.class)
                .block(TIMEOUT);

        if (response == null || response.translations() == null || response.translations().isEmpty()) {
            throw new IllegalStateException("DeepL devolvió una respuesta vacía");
        }
        return response.translations().getFirst().text();
    }
}
