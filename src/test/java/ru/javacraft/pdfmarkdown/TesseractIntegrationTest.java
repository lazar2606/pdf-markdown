package ru.javacraft.pdfmarkdown;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import ru.javacraft.pdfmarkdown.ocr.OcrOptions;
import ru.javacraft.pdfmarkdown.ocr.BundledModels;
import ru.javacraft.pdfmarkdown.cli.ConversionCli;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Проверка настоящего встроенного OCR без исполняемого Tesseract или системных моделей. */
@DisabledIfSystemProperty(named = "pdf.ocr.integration.enabled", matches = "(?i)false")
class TesseractIntegrationTest {
    @TempDir Path temp;

    /** Загружает модель с новым кодом из папки с пробелами и кириллицей вместе со встроенной моделью. */
    @Test void cliRecognizesWithExternalAndBundledModels() throws Exception {
        Path directory = Files.createDirectory(temp.resolve("Языковые модели"));
        Files.write(directory.resolve("test_eng.traineddata"), BundledModels.read("eng"));
        Path input = OcrFixtures.scan(temp.resolve("scan.pdf"));
        Path output = temp.resolve("external-result");
        var messages = new ByteArrayOutputStream();
        try (var stream = new PrintStream(messages, true, StandardCharsets.UTF_8)) {
            int code = ConversionCli.run(new String[]{"convert", input.toString(), output.toString(),
                    "--ocr-tessdata=" + directory, "--ocr-language=test_eng+rus"}, stream, stream);
            assertThat(code).as(messages.toString(StandardCharsets.UTF_8)).isZero();
        }
        assertThat(Files.readString(output.resolve("document.md"))).contains("OCR invoice", "Привет мир");
        assertThat(Files.readString(output.resolve("conversion-report.json")))
                .contains("test_eng+rus").doesNotContain("Языковые модели", "tessdataDirectory");
    }

    /** Считает отсутствие одного запрошенного языка ошибкой всей конвертации. */
    @Test void rejectsMissingExternalModelWithoutPublishingOutput() throws Exception {
        Path directory = Files.createDirectory(temp.resolve("models"));
        var options = ConversionOptions.defaults().withOcr(OcrOptions.defaults().withTessdata(directory, "eng+deu"));
        Path input = OcrFixtures.scan(temp.resolve("scan.pdf"));
        Path output = temp.resolve("missing-result");
        assertThatThrownBy(() -> new PdfMarkdownConverter().convert(input, output, options))
                .isInstanceOf(ConversionException.class).hasMessageContaining("OCR model is missing:").hasMessageContaining("deu.traineddata");
        assertThat(output).doesNotExist();
        PdfAssertions.verifyNoStaging(temp);
    }

    /** Не заменяет повреждённую внешнюю модель встроенной и выявляет частичную загрузку языков. */
    @Test void rejectsCorruptOverrideEvenWithAnotherLanguage() throws Exception {
        Path directory = Files.createDirectory(temp.resolve("models"));
        Files.writeString(directory.resolve("eng.traineddata"), "invalid traineddata");
        var options = ConversionOptions.defaults().withOcr(OcrOptions.defaults().withTessdata(directory, "rus+eng"));
        Path input = OcrFixtures.scan(temp.resolve("scan.pdf"));
        Path output = temp.resolve("corrupt-result");
        assertThatThrownBy(() -> new PdfMarkdownConverter().convert(input, output, options))
                .isInstanceOf(ConversionException.class).hasMessageContaining("Cannot initialize OCR model: eng");
        assertThat(output).doesNotExist();
    }

    /** Распознаёт настоящий скан через CLI без флага OCR, сохраняя автоматический выбор настроек. */
    @Test void cliRecognizesScanByDefault() throws Exception {
        Path input = OcrFixtures.scan(temp.resolve("default-ocr.pdf"));
        Path output = temp.resolve("default-result");
        var messages = new ByteArrayOutputStream();
        try (var stream = new PrintStream(messages, true, StandardCharsets.UTF_8)) {
            int code = ConversionCli.run(new String[]{"convert", input.toString(), output.toString()}, stream, stream);
            assertThat(code).as(messages.toString(StandardCharsets.UTF_8)).isZero();
        }
        assertThat(Files.readString(output.resolve("document.md"))).contains("OCR invoice", "Привет мир");
        assertThat(messages.toString(StandardCharsets.UTF_8)).contains("OCR_APPLIED").doesNotContain("NO_TEXT_LAYER");
    }

    /** Проверяет распознавание русского и английского текста моделями из classpath. */
    @ParameterizedTest
    @ValueSource(ints = {3, 4, 6, 11})
    void recognizesBilingualScanWithoutInstallation(int mode) throws Exception {
        var options = ConversionOptions.defaults().withOcr(new OcrOptions(true, "rus+eng", 120, 300, mode, true));
        Path input = OcrFixtures.scan(temp.resolve("scan.pdf"));
        var result = new PdfMarkdownConverter().convert(input, temp.resolve("result"), options);
        assertThat(Files.readString(result.markdown())).contains("OCR invoice", "Customer Alpha", "Total 125.50", "Привет мир");
        assertThat(result.warnings()).extracting(ConversionResult.Warning::code).containsExactly("OCR_APPLIED");
        PdfAssertions.verifyAssets(result);
    }

    /** Проверяет кириллицу и пробелы в путях исходного скана и выходного документа. */
    @Test void supportsUnicodePaths() throws Exception {
        Path directory = Files.createDirectory(temp.resolve("Книга с пробелами"));
        var options = ConversionOptions.defaults().withOcr(new OcrOptions(true, "rus+eng", 30, 300));
        var result = new PdfMarkdownConverter().convert(OcrFixtures.scan(directory.resolve("скан.pdf")), directory.resolve("текст"), options);
        assertThat(Files.readString(result.markdown())).contains("Привет мир");
    }

    /** Проверяет книжный режим и читаемый JPEG-снимок без пользовательских файлов. */
    @Test void recognizesBookPageAndExportsCompactPreview() throws Exception {
        var options = ConversionOptions.defaults();
        Path input = OcrFixtures.scan(temp.resolve("book-page.pdf"));
        var result = new PdfMarkdownConverter().convert(input, temp.resolve("book"), options);
        assertThat(Files.readString(result.markdown())).contains("OCR invoice", "Привет мир", "assets/page-0001.jpg");
        assertThat(result.images()).isEqualTo(1);
        var preview = javax.imageio.ImageIO.read(result.directory().resolve("assets/page-0001.jpg").toFile());
        assertThat(preview).isNotNull();
        assertThat(preview.getWidth()).isEqualTo(1224);
        preview.flush();
        assertThat(Files.readString(result.directory().resolve("conversion-report.json")))
                .contains("\"automatic\" : true", "\"selection\" : \"automatic\"", "\"bookLayout\" : true");
        PdfAssertions.verifyAssets(result);
    }
}
