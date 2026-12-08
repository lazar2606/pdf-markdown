package ru.javacraft.pdfmarkdown;

import ru.javacraft.pdfmarkdown.render.Markdown;
import ru.javacraft.pdfmarkdown.render.TableRenderer;
import ru.javacraft.pdfmarkdown.ocr.OcrOptions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import javax.imageio.ImageIO;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import static org.assertj.core.api.Assertions.*;

class PdfMarkdownConverterTest {
    @TempDir Path temp;
    private final PdfMarkdownConverter converter = new PdfMarkdownConverter();

    /** Проверяет основные блоки Markdown и расположение таблицы перед иллюстрацией. */
    @Test void restoresHeadingsParagraphsLinksListsTablesAndImages() throws Exception {
        var result = converter.convert(PdfFixtures.mixed(temp.resolve("mixed.pdf")), temp.resolve("result"));
        String markdown = Files.readString(result.markdown());
        assertThat(markdown).contains("# Readable document", "A paragraph continues on the next line.",
                "- First item\n\n- Second item", "https://example.com/a%28b%29", "| Name | Value |", "| Alpha | 42 |", "*Figure caption*");
        assertThat(result.tables()).isEqualTo(1);
        assertThat(result.images()).isEqualTo(1);
        assertThat(markdown.indexOf("| Name")).isLessThan(markdown.indexOf("![Иллюстрация"));
        PdfAssertions.verifyAssets(result);
    }

    /** Проверяет кириллицу и экранирование пользовательского текста и ссылок. */
    @Test void preservesCyrillicAndEscapesMarkdownHtmlAndTableDelimiters() throws Exception {
        var result = converter.convert(PdfFixtures.unicode(temp.resolve("unicode.pdf")), temp.resolve("unicode"));
        assertThat(Files.readString(result.markdown())).contains("Привет, мир!", "&lt;script&gt;", "\\[текст\\]", "\\*звёзды\\*", "A\\|B");
        assertThat(TableRenderer.render(List.of(List.of("A|B", "a\nb"), List.of("<i>", "x"))))
                .contains("A\\|B", "a<br>b", "&lt;i&gt;");
        assertThat(Markdown.safeUri("javascript:alert(1)")).isNull();
    }

    /** Завершает каждую строку разделителем и сохраняет настоящую пустую последнюю ячейку. */
    @Test void formatsFourColumnTablesWithoutTrailingWhitespace() {
        var rows = List.of(List.of("Field", "Description", "Check", "Format"),
                List.of("Quantity", "Nominal amount", "mfr", "Decimal"),
                List.of("Other field", "Optional value", "mfr", ""));
        String expected = """
                | Field | Description | Check | Format |
                | --- | --- | --- | --- |
                | Quantity | Nominal amount | mfr | Decimal |
                | Other field | Optional value | mfr |  |
                """.stripTrailing();
        assertThat(TableRenderer.render(rows)).isEqualTo(expected);
        assertThat(TableRenderer.renderFormatted(rows)).isEqualTo(expected);
    }

    /** Проверяет резервное сохранение скана и векторной графики снимками страниц. */
    @Test void usesPageImageForScansAndPreservesVectors() throws Exception {
        var options = ConversionOptions.defaults().withOcr(OcrOptions.defaults().withEnabled(false));
        var result = converter.convert(PdfFixtures.scanAndVectors(temp.resolve("scan.pdf")), temp.resolve("scan"), options);
        assertThat(result.warnings()).extracting(ConversionResult.Warning::code).contains("NO_TEXT_LAYER", "PAGE_PREVIEW");
        assertThat(Files.readString(result.markdown())).contains("assets/page-0001.png", "assets/page-0002.png", "Vector diagram");
        PdfAssertions.verifyAssets(result);
    }

    /** Проверяет экспорт изображения из Form XObject с поворотом и CropBox. */
    @Test void extractsImagesInsideFormsAndHonorsPageRotationAndCrop() throws Exception {
        var result = converter.convert(PdfFixtures.form(temp.resolve("form.pdf")), temp.resolve("form"));
        assertThat(result.images()).isEqualTo(1);
        try (var files = Files.list(result.directory().resolve("assets"))) {
            var image = ImageIO.read(files.findFirst().orElseThrow().toFile());
            assertThat(image.getWidth()).isBetween(119, 121);
            assertThat(image.getHeight()).isBetween(199, 201);
        }
    }

    /** Выводит только видимый текст при смещённом CropBox и любом прямом повороте. */
    @ParameterizedTest
    @ValueSource(ints = {0, 90, 180, 270})
    void excludesTextOutsideCropBox(int rotation) throws Exception {
        Path pdf = PdfFixtures.croppedText(temp.resolve("cropped.pdf"), rotation, true);
        var result = converter.convert(pdf, temp.resolve("result"));
        assertThat(Files.readString(result.markdown())).contains("Inside crop").doesNotContain("Outside crop");
    }

    /** Проверяет чтение колонок и отделение числовой таблицы от прозы с цифрами. */
    @Test void readsColumnsBeforeMovingRightAndDetectsBorderlessTables() throws Exception {
        Path pdf = PdfFixtures.columns(temp.resolve("columns.pdf"));
        String markdown = Files.readString(converter.convert(pdf, temp.resolve("columns"), withoutBorderlessDetection()).markdown());
        assertThat(markdown.indexOf("Left column words line 3")).isLessThan(markdown.indexOf("Right column words line 0"));
        var result = converter.convert(pdf, temp.resolve("tables"));
        assertThat(result.tables()).isEqualTo(1);
        assertThat(Files.readString(result.markdown())).contains("| Item | Count | Price |", "| Item 3 | 30 | $6 |");
    }

    /** Возвращает настройки с отключённым эвристическим поиском таблиц без рамок. */
    private ConversionOptions withoutBorderlessDetection() {
        var defaults = ConversionOptions.defaults();
        return new ConversionOptions("", true, false, defaults.maxPages(), defaults.maxInputBytes(),
                defaults.maxAssets(), defaults.maxRenderedPixels(), defaults.maxOutputBytes(), defaults.renderDpi());
    }

    /** Проверяет сохранение оригинала таблицы с пустой ячейкой для ручной сверки. */
    @Test void flagsSparseTablesAndProvidesOriginalPageForReview() throws Exception {
        var result = converter.convert(PdfFixtures.sparseTable(temp.resolve("sparse.pdf")), temp.resolve("sparse"));
        assertThat(result.tables()).isEqualTo(1);
        assertThat(result.warnings()).extracting(ConversionResult.Warning::code).contains("TABLE_LAYOUT_REVIEW", "PAGE_PREVIEW");
        assertThat(Files.readString(result.markdown())).contains("| Missing value |  |", "assets/page-0001.png");
        PdfAssertions.verifyAssets(result);
    }

    /** Проверяет удаление колонтитулов без потери уникальных заголовков. */
    @Test void removesRepeatedMarginsButKeepsUniqueHeadings() throws Exception {
        var result = converter.convert(PdfFixtures.margins(temp.resolve("margins.pdf")), temp.resolve("margins"));
        assertThat(Files.readString(result.markdown())).doesNotContain("Running header", "\nPage 1")
                .contains("# Chapter 1", "# Chapter 3", "page-3");
    }

    /** Проверяет отсутствие частичного результата после ошибки разбора PDF. */
    @Test void rejectsInvalidPdfWithoutPartialOutput() throws Exception {
        Path input = Files.writeString(temp.resolve("bad.pdf"), "not a PDF");
        assertThatThrownBy(() -> converter.convert(input, temp.resolve("bad"))).isInstanceOf(ConversionException.class);
        assertThat(temp.resolve("bad")).doesNotExist();
        PdfAssertions.verifyNoStaging(temp);
    }

    /** Проверяет ошибку отсутствующего пароля и запрет извлечения для читателя. */
    @Test void rejectsMissingPasswordAndForbiddenExtraction() throws Exception {
        Path input = PdfFixtures.encrypted(temp.resolve("encrypted.pdf"));
        assertThatThrownBy(() -> converter.convert(input, temp.resolve("locked")))
                .isInstanceOfSatisfying(ConversionException.class, error -> assertThat(error.reason()).isEqualTo(ConversionException.Reason.PASSWORD_REQUIRED));
        assertThatThrownBy(() -> converter.convert(input, temp.resolve("forbidden"), ConversionOptions.defaults().withPassword("reader")))
                .isInstanceOfSatisfying(ConversionException.class, error -> assertThat(error.reason()).isEqualTo(ConversionException.Reason.EXTRACTION_FORBIDDEN));
        PdfAssertions.verifyNoStaging(temp);
    }

    /** Проверяет доступ владельца и запрет перезаписи существующего результата. */
    @Test void allowsOwnerButNeverOverwritesExistingResult() throws Exception {
        Path input = PdfFixtures.encrypted(temp.resolve("encrypted.pdf"));
        var result = converter.convert(input, temp.resolve("owner"), ConversionOptions.defaults().withPassword("owner"));
        assertThat(result.markdown()).exists();
        assertThatThrownBy(() -> converter.convert(input, result.directory())).isInstanceOf(java.nio.file.FileAlreadyExistsException.class);
        PdfAssertions.verifyNoStaging(temp);
    }

    /** Проверяет лимиты входного файла и пикселей с очисткой временных результатов. */
    @Test void rejectsResourceLimitsWithoutPartialOutput() throws Exception {
        Path input = PdfFixtures.encrypted(temp.resolve("encrypted.pdf"));
        var tiny = new ConversionOptions("owner", true, true, 1, 1, 1, 100, 100, 72);
        assertThatThrownBy(() -> converter.convert(input, temp.resolve("limit"), tiny))
                .isInstanceOfSatisfying(ConversionException.class, error -> assertThat(error.reason()).isEqualTo(ConversionException.Reason.LIMIT_EXCEEDED));
        var pixels = new ConversionOptions("owner", true, true, 1, 1000000, 1, 100, 1000000, 72);
        assertThatThrownBy(() -> converter.convert(input, temp.resolve("pixels"), pixels)).isInstanceOf(ConversionException.class);
        assertThat(temp.resolve("pixels")).doesNotExist();
        PdfAssertions.verifyNoStaging(temp);
    }
}
