package com.graso.anitrack.translation.client;

/** Proveedor de traducción automática (Azure Translator o DeepL). */
public interface TranslationClient {

    /** Sin clave configurada el proveedor queda desactivado y se sirve el texto original. */
    boolean isEnabled();

    /**
     * Idioma destino en mayúsculas ("ES"). Forma parte del hash de cada traducción guardada,
     * así que tiene que ser igual entre proveedores para no volver a traducir todo al cambiar.
     */
    String getTargetLang();

    /**
     * Traduce HTML de inglés al idioma destino respetando las etiquetas.
     *
     * @throws TranslationProviderException si el proveedor responde con un error conocido
     *         (cuota agotada, clave inválida, demasiadas peticiones)
     */
    String translateHtml(String html);
}
