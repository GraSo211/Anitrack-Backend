package com.graso.anitrack.config;

import com.graso.anitrack.game.media.MediaService;
import io.netty.channel.ChannelOption;
import io.netty.handler.timeout.ReadTimeoutHandler;
import io.netty.handler.timeout.WriteTimeoutHandler;
import org.springframework.beans.factory.annotation.Value;
import reactor.core.publisher.Mono;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.reactive.ReactorClientHttpConnector;
import org.springframework.web.reactive.function.client.ExchangeFilterFunction;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.netty.http.client.HttpClient;
import reactor.netty.resources.ConnectionProvider;

import java.time.Duration;
import java.util.concurrent.TimeUnit;

@Configuration
public class WebClientConfiguration {

    private HttpClient createHttpClient() {
        ConnectionProvider provider = ConnectionProvider.builder("anitrack-pool")
                .maxConnections(50)
                .pendingAcquireMaxCount(100)
                .pendingAcquireTimeout(Duration.ofSeconds(10))
                .maxIdleTime(Duration.ofSeconds(30))
                .build();

        return HttpClient.create(provider)
                .option(ChannelOption.CONNECT_TIMEOUT_MILLIS, 5000)
                .doOnConnected(conn -> conn
                        .addHandlerLast(new ReadTimeoutHandler(10, TimeUnit.SECONDS))
                        .addHandlerLast(new WriteTimeoutHandler(10, TimeUnit.SECONDS)));
    }

    @Bean
    public WebClient aniListWebClient() {
        return WebClient.builder()
                .baseUrl("https://graphql.anilist.co")
                .defaultHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .clientConnector(new ReactorClientHttpConnector(createHttpClient()))
                // las recomendaciones con sus relaciones rondan los 400 KB (límite por defecto: 256 KB)
                .codecs(codecs -> codecs.defaultCodecs().maxInMemorySize(4 * 1024 * 1024))
                .build();
    }

    @Bean
    public WebClient animeThemesWebClient() {
        return WebClient.builder()
                .baseUrl("https://graphql.animethemes.moe/")
                .clientConnector(new ReactorClientHttpConnector(createHttpClient()))
                // el recap pide varios animes juntos y los largos tienen decenas de openings
                .codecs(codecs -> codecs.defaultCodecs().maxInMemorySize(4 * 1024 * 1024))
                .build();
    }

    /** Imágenes y audio de los juegos. No sigue redirecciones y corta los archivos demasiado grandes. */
    @Bean
    public WebClient gameMediaWebClient() {
        return WebClient.builder()
                .clientConnector(new ReactorClientHttpConnector(createHttpClient().followRedirect(false)))
                .codecs(codecs -> codecs.defaultCodecs().maxInMemorySize(MediaService.MAX_BYTES))
                .build();
    }

    @Bean
    public WebClient myAnimeListWebClientSecondVersion() {
        return WebClient.builder()
                .baseUrl("https://api.myanimelist.net/")
                .clientConnector(new ReactorClientHttpConnector(createHttpClient()))
                .filter(failOnRedirect())
                .codecs(codecs -> codecs.defaultCodecs().maxInMemorySize(4 * 1024 * 1024))
                .build();
    }

    /**
     * Las claves del plan Free de DeepL terminan en ":fx" y usan otro host que las Pro.
     * Sin clave se crea igual (DeepLClient queda desactivado y nunca lo usa).
     */
    @Bean
    public WebClient deepLWebClient(@Value("${deepl.api-key:}") String apiKey) {
        String baseUrl = apiKey.endsWith(":fx") ? "https://api-free.deepl.com" : "https://api.deepl.com";
        WebClient.Builder builder = WebClient.builder()
                .baseUrl(baseUrl)
                .defaultHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .clientConnector(new ReactorClientHttpConnector(createHttpClient()));
        if (!apiKey.isBlank()) {
            builder.defaultHeader(HttpHeaders.AUTHORIZATION, "DeepL-Auth-Key " + apiKey);
        }
        return builder.build();
    }

    /**
     * Azure AI Translator. Un recurso creado en una región (no "global") exige también la región.
     * Sin clave se crea igual (AzureTranslatorClient queda desactivado y nunca lo usa).
     */
    @Bean
    public WebClient azureTranslatorWebClient(
            @Value("${translation.azure.endpoint:https://api.cognitive.microsofttranslator.com}") String endpoint,
            @Value("${translation.azure.key:}") String key,
            @Value("${translation.azure.region:}") String region) {
        WebClient.Builder builder = WebClient.builder()
                .baseUrl(endpoint)
                .defaultHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .clientConnector(new ReactorClientHttpConnector(createHttpClient()));
        if (!key.isBlank()) {
            builder.defaultHeader("Ocp-Apim-Subscription-Key", key);
        }
        if (!region.isBlank()) {
            builder.defaultHeader("Ocp-Apim-Subscription-Region", region);
        }
        return builder.build();
    }

    /**
     * MAL responde 307 cuando su capa anti-abuso redirige; sin esto el body vacío se
     * confunde con una respuesta válida. Convertirlo en excepción permite tratarlo
     * como throttle y reintentar.
     */
    private ExchangeFilterFunction failOnRedirect() {
        return (request, next) -> next.exchange(request)
                .flatMap(response -> response.statusCode().is3xxRedirection()
                        ? response.createException().flatMap(Mono::error)
                        : Mono.just(response));
    }
}
