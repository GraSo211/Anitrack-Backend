package com.graso.anitrack.game.media;

import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

/** Convierte un video con ffmpeg a dos MP4 livianos que abre cualquier navegador, sin sus datos: el título delataría la respuesta. */
@Component
public class VideoTranscoder {

    private static final int TIMEOUT_MINUTES = 10;
    private static final int MAX_SECONDS = 150;
    private static final int HEIGHT = 480;
    /** El difuminado va en el archivo, no solo en la página: con tan pocos puntos no hay detalle que recuperar. */
    private static final int BLURRED_HEIGHT = 36;

    /** Una sola lectura del original para las dos versiones: decodificarlo es lo más caro. */
    public void transcode(Path source, Path clear, Path blurred) throws IOException {
        String filter = "[0:v:0]split=2[a][b];"
                + "[a]scale=-2:'min(" + HEIGHT + ",trunc(ih/2)*2)',format=yuv420p[clear];"
                + "[b]scale=-2:" + BLURRED_HEIGHT + ":flags=area,format=yuv420p[blurred]";
        List<String> command = new ArrayList<>(List.of("ffmpeg", "-nostdin", "-y", "-v", "error",
                "-protocol_whitelist", "file", "-threads", "2", "-i", source.toString(), "-filter_complex", filter));
        command.addAll(output("[clear]", "600k", clear));
        command.addAll(output("[blurred]", "60k", blurred));
        Process process = new ProcessBuilder(command)
                .redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
        try {
            if (!process.waitFor(TIMEOUT_MINUTES, TimeUnit.MINUTES)) {
                throw new MediaProcessingException("ffmpeg tardó demasiado");
            }
            if (process.exitValue() != 0 || Files.size(clear) == 0 || Files.size(blurred) == 0) {
                throw new MediaProcessingException("ffmpeg no pudo leer el video");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new MediaProcessingException("Conversión interrumpida");
        } finally {
            process.destroyForcibly();
        }
    }

    private static List<String> output(String video, String maxRate, Path target) {
        return List.of("-map", video, "-map", "0:a:0", "-map_metadata", "-1", "-map_chapters", "-1", "-t", String.valueOf(MAX_SECONDS),
                "-c:v", "libx264", "-preset", "veryfast", "-crf", "26", "-maxrate", maxRate, "-bufsize", "1200k", "-threads", "2",
                "-c:a", "aac", "-b:a", "96k", "-ac", "2", "-ar", "44100", "-movflags", "+faststart", target.toString());
    }
}
