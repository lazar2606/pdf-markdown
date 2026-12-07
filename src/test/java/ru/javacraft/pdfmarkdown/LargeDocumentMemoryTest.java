package ru.javacraft.pdfmarkdown;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.TimeUnit;
import static org.assertj.core.api.Assertions.assertThat;

/** Опциональная проверка 500 независимых сканов и иллюстрированных страниц с ограниченным heap. */
@EnabledIfSystemProperty(named = "pdf.memory.integration.enabled", matches = "(?i)true")
class LargeDocumentMemoryTest {
    /** Требует полного успешного результата из отдельного процесса, включая 500-й настоящий OCR. */
    @ParameterizedTest(name = "500 pages: {0}")
    @ValueSource(strings = {"digital", "scanned"})
    void convertsFiveHundredPagesWithBoundedHeap(String kind) throws Exception {
        Path work = workspace(kind);
        Path input = LargePdfFixtures.illustrated(work.resolve("input.pdf"), kind.equals("scanned"));
        Path output = work.resolve("converted"), log = work.resolve("cli.log");
        Process process = start(input, output, work, log);
        Files.writeString(work.resolve("pid.txt"), Long.toString(process.pid()));
        try {
            assertThat(process.waitFor(30, TimeUnit.MINUTES)).as("500-page conversion finished within timeout").isTrue();
            assertThat(process.exitValue()).as(Files.readString(log)).isZero();
            verify(output, work.resolve("memory.json"), kind);
            assertThat(Files.readString(log)).doesNotContain("OutOfMemoryError");
        } finally { process.destroyForcibly(); }
    }

    /** Создаёт новый диагностический каталог без перезаписи предыдущих результатов. */
    private Path workspace(String kind) throws Exception {
        Path root = Files.createDirectories(Path.of("target", "memory-diagnostics").toAbsolutePath());
        return Files.createTempDirectory(root, kind + "-");
    }

    /** Ограничивает память самой программы независимо от памяти Maven и генератора PDF. */
    private Process start(Path input, Path output, Path work, Path log) throws Exception {
        String heap = System.getProperty("pdf.memory.heap.mb", "256");
        String java = Path.of(System.getProperty("java.home"), "bin", "java").toString();
        List<String> command = List.of(java, "-Xms64m", "-Xmx" + heap + "m", "-XX:+ExitOnOutOfMemoryError",
                "-Djava.awt.headless=true", "-Dfile.encoding=UTF-8", "-Xlog:gc:file=gc.log:time,level,tags",
                "-Dpdfbox.fontcache=" + work, "-Dorg.bytedeco.javacpp.cachedir=" + Path.of("target", "javacpp-cache").toAbsolutePath(),
                "-cp", System.getProperty("java.class.path"), LargeDocumentMemoryProbe.class.getName(),
                input.toString(), output.toString(), work.resolve("memory.json").toString());
        return new ProcessBuilder(command).directory(work.toFile()).redirectErrorStream(true).redirectOutput(log.toFile()).start();
    }

    /** Проверяет все страницы, изображения, фактический OCR и измерение памяти в дочернем процессе. */
    private void verify(Path output, Path memory, String kind) throws Exception {
        var mapper = new ObjectMapper();
        var report = mapper.readTree(output.resolve("conversion-report.json").toFile());
        String markdown = Files.readString(output.resolve("document.md"));
        assertThat(report.get("pages").asInt()).isEqualTo(500);
        assertThat(markdown.lines().filter(line -> line.startsWith("<!-- Page ")).count()).isEqualTo(500);
        assertThat(markdown).contains("<a id=\"page-500\"></a>", kind.equals("scanned") ? "Memory scan" : "Digital memory page 500");
        assertThat(report.get("images").asInt()).isGreaterThanOrEqualTo(500);
        assertThat(report.get("ocrPages").size()).isEqualTo(kind.equals("scanned") ? 500 : 0);
        if (kind.equals("scanned")) assertThat(report.get("warnings")).allSatisfy(w -> assertThat(w.get("code").asText()).isEqualTo("OCR_APPLIED"));
        var metrics = mapper.readTree(memory.toFile());
        assertThat(metrics.get("sampledPeakHeapBytes").asLong()).isPositive().isLessThanOrEqualTo(metrics.get("maxHeapBytes").asLong());
        PdfAssertions.verifyAssets(new ConversionResult(output, output.resolve("document.md"), 500, report.get("tables").asInt(),
                report.get("images").asInt(), List.of()));
    }
}
