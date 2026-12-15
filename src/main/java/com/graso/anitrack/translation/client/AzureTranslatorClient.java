package com.graso.anitrack.translation.client;

import com.graso.anitrack.translation.client.dto.AzureTranslateRequest;
import com.graso.anitrack.translation.client.dto.AzureTranslateResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Azure AI Translator (API de texto v3). El plan gratis F0 trae 2 millones de caracteres por mes;
 * al agotarlos responde 403 con código 403001 hasta el mes siguiente, sin cobrar.
 */
@Component
public class AzureTranslatorClient implements TranslationClient {

    private static final Duration TIMEOUT = Duration.ofSeconds(5);
    private static final int QUOTA_EXCEEDED_CODE = 403001;
    private static final Pattern ERROR_CODE = Pattern.compile("\"code\"\\s*:\\s*(\\d+)");

    private final WebClient azureTranslatorWebClient;
    private final boolean enabled;
    private final String targetLang;

    public AzureTranslatorClient(WebClient azureTranslatorWebClient,
                                 @Value("${translation.azure.key:}") String key,
                                 @Value("${translation.target-lang:ES}") String targetLang) {
        this.azureTranslatorWebClient = azureTranslatorWebClient;
        this.enabled = key != null && !key.isBlank();
        this.targetLang = targetLang.toUpperCase(Locale.ROOT);
    }

    @Override
    public boolean isEnabled() {
        return enabled;
    }

    @Override
    public String getTargetLang() {
        return targetLang;
    }

    @Override
    public String translateHtml(String html) {
        AzureTranslateResponse[] response;
        try {
            response = azureTranslatorWebClient
                    .post()
                    .uri(uri -> uri.path("/translate")
                            .queryParam("api-version", "3.0")
                            .queryParam("from", "en")
                            .queryParam("to", targetLang.toLowerCase(Locale.ROOT))
                            .queryParam("textType", "html")
                            .build())
                    .bodyValue(List.of(new AzureTranslateRequest(html)))
                    .retrieve()
                    .bodyToMono(AzureTranslateResponse[].class)
                    .block(TIMEOUT);
        } catch (WebClientResponseException e) {
            throw toProviderException(e.getStatusCode().value(), e.getResponseBodyAsString(), e);
        }

        if (response == null || response.length == 0 || response[0].translations() == null
                || response[0].translations().isEmpty()) {
            throw new IllegalStateException("Azure Translator devolvió una respuesta vacía");
        }
        return response[0].translations().getFirst().text();
    }

    /** Azure manda el detalle en {"error":{"code":403001,...}}: el código dice si es cuota o clave. */
    static TranslationProviderException toProviderException(int status, String body, Throwable cause) {
        Integer code = errorCode(body);
        TranslationProviderException.Reason reason;
        if (code != null && code == QUOTA_EXCEEDED_CODE) {
            reason = TranslationProviderException.Reason.QUOTA_EXCEEDED;
        } else if (status == 401 || status == 403) {
            reason = TranslationProviderException.Reason.INVALID_KEY;
        } else if (status == 429) {
            reason = TranslationProviderException.Reason.RATE_LIMITED;
        } else {
            reason = TranslationProviderException.Reason.OTHER;
        }
        return new TranslationProviderException(reason, status,
                "Azure Translator respondió " + status + (code != null ? " (" + code + ")" : ""), cause);
    }

    private static Integer errorCode(String body) {
        if (body == null) {
            return null;
        }
        Matcher m = ERROR_CODE.matcher(body);
        return m.find() ? Integer.valueOf(m.group(1)) : null;
    }
}
