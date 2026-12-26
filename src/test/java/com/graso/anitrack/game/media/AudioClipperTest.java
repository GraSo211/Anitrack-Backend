package com.graso.anitrack.game.media;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class AudioClipperTest {

    @TempDir static Path dir;
    private final AudioClipper clipper = new AudioClipper();

    @BeforeAll
    static void needsFfmpeg() {
        assumeTrue(run("ffmpeg", "-version") != null, "ffmpeg no está instalado");
    }

    /** Dos segundos de silencio y diez de tono, con el nombre de la canción en los datos del archivo. */
    private byte[] song() throws Exception {
        Path file = dir.resolve("song.ogg");
        run("ffmpeg", "-y", "-v", "error", "-f", "lavfi", "-i", "sine=frequency=440:duration=10", "-af", "adelay=2000",
                "-metadata", "title=SECRETO", "-c:a", "libopus", file.toString());
        return Files.readAllBytes(file);
    }

    @Test
    void cutsWithoutLeavingTheTitleOrLeadingSilence() throws Exception {
        Path out = Files.write(dir.resolve("clip.mp3"), clipper.clip(song(), 3));
        String info = run("ffprobe", "-v", "error", "-show_entries", "format=duration:format_tags", "-of", "default=nw=1", out.toString());
        assertThat(Double.parseDouble(info.lines().filter(l -> l.startsWith("duration=")).findFirst().orElseThrow().substring(9))).isCloseTo(3, within(0.1));
        assertThat(info).doesNotContain("SECRETO");
        assertThat(new String(Files.readAllBytes(out), java.nio.charset.StandardCharsets.ISO_8859_1)).doesNotContain("SECRETO");
        String silence = run("ffmpeg", "-i", out.toString(), "-af", "silencedetect=noise=-50dB:d=0.5", "-f", "null", "-");
        assertThat(silence).doesNotContain("silence_start");
    }

    @Test
    void rejectsWhatIsNotAudioAndCleansUp() throws Exception {
        long before = leftovers();
        assertThatThrownBy(() -> clipper.clip("no es audio".getBytes(), 3)).isInstanceOf(MediaUnavailableException.class);
        clipper.clip(song(), 3);
        assertThat(leftovers()).isEqualTo(before);
    }

    private static long leftovers() throws Exception {
        try (var files = Files.list(Path.of(System.getProperty("java.io.tmpdir")))) {
            return files.filter(f -> f.getFileName().toString().startsWith("anitrack-clip")).count();
        }
    }

    private static String run(String... command) {
        try {
            Process process = new ProcessBuilder(new ArrayList<>(List.of(command))).redirectErrorStream(true).start();
            process.getOutputStream().close();
            String output = new String(process.getInputStream().readAllBytes());
            process.waitFor();
            return output;
        } catch (Exception e) {
            return null;
        }
    }
}
