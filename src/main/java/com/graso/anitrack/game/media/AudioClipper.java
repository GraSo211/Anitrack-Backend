package com.graso.anitrack.game.media;

import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;

/** Recorta canciones con ffmpeg y borra sus datos: el título delataría la respuesta. */
@Component
public class AudioClipper {

    private static final int TIMEOUT_SECONDS = 30;
    private static final double FADE_SECONDS = 0.2;
    private final Semaphore slots = new Semaphore(2);

    /** MP3 con los primeros {@code seconds} segundos de música, o entera si dura menos, sin el silencio inicial. */
    public byte[] clip(byte[] source, int seconds) {
        Path input = null;
        Path output = null;
        boolean acquired = false;
        try {
            acquired = slots.tryAcquire(3 * TIMEOUT_SECONDS, TimeUnit.SECONDS);
            if (!acquired) {
                throw new MediaProcessingException("Demasiados recortes a la vez");
            }
            input = Files.createTempFile("anitrack-clip", ".in");
            output = Files.createTempFile("anitrack-clip", ".mp3");
            Files.write(input, source);
            run(input, output, seconds);
            return Files.readAllBytes(output);
        } catch (IOException e) {
            throw new MediaProcessingException("No se pudo recortar el audio: " + e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new MediaProcessingException("Recorte interrumpido");
        } finally {
            delete(input);
            delete(output);
            if (acquired) {
                slots.release();
            }
        }
    }

    private static void run(Path input, Path output, int seconds) throws IOException, InterruptedException {
        String filter = "silenceremove=start_periods=1:start_threshold=-50dB,atrim=duration=" + seconds
                + ",afade=t=out:st=" + (seconds - FADE_SECONDS) + ":d=" + FADE_SECONDS;
        Process process = new ProcessBuilder(List.of("ffmpeg", "-nostdin", "-y", "-v", "error", "-protocol_whitelist", "file",
                "-i", input.toString(), "-map", "0:a:0", "-map_metadata", "-1", "-af", filter,
                "-ac", "2", "-ar", "44100", "-c:a", "libmp3lame", "-b:a", "128k", output.toString()))
                .redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
        try {
            if (!process.waitFor(TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
                throw new MediaProcessingException("ffmpeg tardó demasiado");
            }
            if (process.exitValue() != 0 || Files.size(output) == 0) {
                throw new MediaUnavailableException("ffmpeg no pudo leer el audio");
            }
        } finally {
            process.destroyForcibly();
        }
    }

    private static void delete(Path file) {
        if (file != null) {
            try {
                Files.deleteIfExists(file);
            } catch (IOException ignored) {
                // queda en la carpeta temporal; el sistema la limpia
            }
        }
    }
}
