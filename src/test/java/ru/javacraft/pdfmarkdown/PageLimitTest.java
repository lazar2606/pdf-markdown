package ru.javacraft.pdfmarkdown;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.Files;
import java.nio.file.Path;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import ru.javacraft.pdfmarkdown.cli.ConversionCli;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;

/** Проверяет реальную обработку предельного числа страниц и отказ за границей лимита. */
class PageLimitTest {
    @TempDir Path temp;

    /** Принимает страницу на границе явно выбранного положительного лимита. */
    @Test void acceptsFiveHundredPagesWithExplicitLimit() throws Exception {
        var input = LargePdfFixtures.text(temp.resolve("500.pdf"), 500);
        var result = new PdfMarkdownConverter().convert(input, temp.resolve("accepted"), ConversionOptions.defaults().withMaxPages(500));
        assertThat(result.pages()).isEqualTo(500);
        String markdown = Files.readString(result.markdown());
        assertThat(markdown).contains("Digital memory page 1", "Digital memory page 500", "<a id=\"page-500\"></a>");
        assertThat(markdown.lines().filter(line -> line.startsWith("<!-- Page ")).count()).isEqualTo(500);
        assertThat(result.warnings()).isEmpty();
    }

    /** Отклоняет 501-ю страницу контролируемой ошибкой без частичного результата. */
    @Test void rejectsFiveHundredAndOnePagesWithoutPartialOutput() throws Exception {
        var input = LargePdfFixtures.text(temp.resolve("501.pdf"), 501);
        Path output = temp.resolve("rejected");
        assertThatThrownBy(() -> new PdfMarkdownConverter().convert(input, output, ConversionOptions.defaults().withMaxPages(500)))
                .isInstanceOfSatisfying(ConversionException.class,
                        error -> assertThat(error.reason()).isEqualTo(ConversionException.Reason.LIMIT_EXCEEDED));
        assertThat(output).doesNotExist();
        PdfAssertions.verifyNoStaging(temp);
    }

    /** Конвертирует через CLI тысячу страниц без дополнительных флагов и проверяет последнюю страницу. */
    @Test void convertsThousandPagesWithoutPageLimitByDefault() throws Exception {
        assertThat(ConversionOptions.defaults().maxPages()).isZero();
        var input = LargePdfFixtures.text(temp.resolve("1000.pdf"), 1000);
        Path output = temp.resolve("unlimited");
        var messages = new ByteArrayOutputStream();
        try (var stream = new PrintStream(messages, true, StandardCharsets.UTF_8)) {
            assertThat(ConversionCli.run(new String[]{"convert", input.toString(), output.toString()}, stream, stream))
                    .as(messages.toString(StandardCharsets.UTF_8)).isZero();
        }
        String markdown = Files.readString(output.resolve("document.md"));
        assertThat(markdown).contains("Digital memory page 1000", "<a id=\"page-1000\"></a>");
        assertThat(markdown.lines().filter(line -> line.startsWith("<!-- Page ")).count()).isEqualTo(1000);
    }

    /** Меняет только ограничение страниц и отбрасывает отрицательные значения. */
    @Test void preservesOtherOptionsWhenChangingPageLimit() {
        var defaults = ConversionOptions.defaults();
        var options = defaults.withPassword("secret").withOcr(defaults.ocr().withEnabled(false));
        var bounded = options.withMaxPages(750);
        assertThat(bounded.maxPages()).isEqualTo(750);
        assertThat(bounded.withMaxPages(0).maxPages()).isZero();
        assertThat(bounded.password()).isEqualTo("secret");
        assertThat(bounded.ocr()).isEqualTo(options.ocr());
        assertThat(bounded.maxInputBytes()).isEqualTo(options.maxInputBytes());
        assertThatThrownBy(() -> options.withMaxPages(-1)).isInstanceOf(IllegalArgumentException.class);
    }
}
