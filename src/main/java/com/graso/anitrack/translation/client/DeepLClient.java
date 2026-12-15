package com.graso.anitrack.translation.client;

import com.graso.anitrack.translation.client.dto.DeepLTranslateRequest;
import com.graso.anitrack.translation.client.dto.DeepLTranslateResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import java.time.Duration;
import java.util.List;

@Component
public class DeepLClient implements TranslationClient {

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

    /** Sin DEEPL_API_KEY este proveedor queda desactivado. */
    @Override
    public boolean isEnabled() {
        return enabled;
    }

    @Override
    public String getTargetLang() {
        return targetLang;
    }

    /**
     * Traduce HTML de inglés al idioma destino. DeepL respeta las etiquetas con tag_handling=html.
     *
     * @throws TranslationProviderException si DeepL responde con error
     *         (456 = cuota agotada, 429 = demasiadas peticiones, 403 = clave inválida)
     */
    @Override
    public String translateHtml(String html) {
        DeepLTranslateRequest body = new DeepLTranslateRequest(List.of(html), "EN", targetLang, "html");

        DeepLTranslateResponse response;
        try {
            response = deepLWebClient
                    .post()
                    .uri("/v2/translate")
                    .bodyValue(body)
                    .retrieve()
                    .bodyToMono(DeepLTranslateResponse.class)
                    .block(TIMEOUT);
        } catch (WebClientResponseException e) {
            throw toProviderException(e.getStatusCode().value(), e);
        }

        if (response == null || response.translations() == null || response.translations().isEmpty()) {
            throw new IllegalStateException("DeepL devolvió una respuesta vacía");
        }
        return response.translations().getFirst().text();
    }

    static TranslationProviderException toProviderException(int status, Throwable cause) {
        TranslationProviderException.Reason reason = switch (status) {
            case 456 -> TranslationProviderException.Reason.QUOTA_EXCEEDED;
            case 401, 403 -> TranslationProviderException.Reason.INVALID_KEY;
            case 429 -> TranslationProviderException.Reason.RATE_LIMITED;
            default -> TranslationProviderException.Reason.OTHER;
        };
        return new TranslationProviderException(reason, status, "DeepL respondió " + status, cause);
    }
}
