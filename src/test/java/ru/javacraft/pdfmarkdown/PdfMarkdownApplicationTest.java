package ru.javacraft.pdfmarkdown;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;
import static org.assertj.core.api.Assertions.assertThat;

/** Проверяет кодировку реальной точки входа в отдельной JVM. */
class PdfMarkdownApplicationTest {
    private static final String OUTPUT_NAME = "café";

    @TempDir Path temp;

    /** Сохраняет Unicode-путь в stdout и кириллицу в stderr даже при ASCII-кодировке JVM. */
    @Test void writesUtf8RegardlessOfDefaultEncoding() throws Exception {
        OcrFixtures.scan(temp.resolve("scan.pdf"));
        Path stdout = temp.resolve("stdout.log");
        Path stderr = temp.resolve("stderr.log");
        Process process = start(stdout, stderr);
        try {
            assertThat(process.waitFor(30, TimeUnit.SECONDS)).as("CLI completed within timeout").isTrue();
            assertThat(process.exitValue()).as(Files.readString(stderr)).isZero();
            assertThat(Files.readString(stdout)).contains(OUTPUT_NAME, "Pages: 1");
            assertThat(Files.readString(stderr)).contains("NO_TEXT_LAYER", "Нет текстового слоя");
        } finally {
            process.destroyForcibly();
        }
    }

    /** Перенаправляет сырые байты обоих потоков, исключая влияние терминала и зависания каналов. */
    private Process start(Path stdout, Path stderr) throws Exception {
        String java = Path.of(System.getProperty("java.home"), "bin", "java").toString();
        return new ProcessBuilder(java, "-Dfile.encoding=US-ASCII", "-Dsun.stdout.encoding=US-ASCII",
                "-Dsun.stderr.encoding=US-ASCII", "-Dpdfbox.fontcache=.",
                "-cp", System.getProperty("java.class.path"), CliProcess.class.getName())
                .directory(temp.toFile())
                .redirectOutput(stdout.toFile()).redirectError(stderr.toFile()).start();
    }

    static final class CliProcess {
        /** Передаёт Unicode-путь в CLI без перекодирования аргументов при запуске JVM. */
        public static void main(String[] args) {
            PdfMarkdownApplication.main(new String[]{"convert", "scan.pdf", OUTPUT_NAME, "--ocr=false"});
        }
    }
}
