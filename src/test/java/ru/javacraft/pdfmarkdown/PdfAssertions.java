package ru.javacraft.pdfmarkdown;

import java.nio.file.Files;
import java.nio.file.Path;
import static org.assertj.core.api.Assertions.assertThat;

final class PdfAssertions {
    /** Запрещает создание экземпляров общих проверок результата. */
    private PdfAssertions() { }

    /** Проверяет существование всех изображений, указанных в Markdown. */
    static void verifyAssets(ConversionResult result) throws Exception {
        String markdown = Files.readString(result.markdown());
        var matcher = java.util.regex.Pattern.compile("\\((assets/[^)]+)\\)").matcher(markdown);
        int count = 0;
        while (matcher.find()) {
            assertThat(result.directory().resolve(matcher.group(1))).isRegularFile();
            count++;
        }
        assertThat(count).isEqualTo(result.images());
        assertThat(result.directory().resolve("conversion-report.json")).isRegularFile();
    }

    /** Проверяет удаление всех неопубликованных временных папок конвертера. */
    static void verifyNoStaging(Path directory) throws Exception {
        try (var files = Files.list(directory)) {
            assertThat(files).noneMatch(path -> path.getFileName().toString().startsWith(".pdf-markdown-"));
        }
    }

}
