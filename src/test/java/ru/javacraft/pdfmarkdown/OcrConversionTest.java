package ru.javacraft.pdfmarkdown;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import ru.javacraft.pdfmarkdown.model.Layout.Glyph;
import ru.javacraft.pdfmarkdown.ocr.OcrEngine;
import ru.javacraft.pdfmarkdown.ocr.OcrOptions;
import ru.javacraft.pdfmarkdown.ocr.layout.OcrPage;
import javax.imageio.ImageIO;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import static org.assertj.core.api.Assertions.*;

class OcrConversionTest {
    @TempDir Path temp;

    /** Проверяет, что явное отключение OCR предотвращает обращение к движку. */
    @Test void disabledOcrNeverCallsTheEngine() throws Exception {
        var converter = new PdfMarkdownConverter(unexpectedEngine());
        var options = ConversionOptions.defaults().withOcr(OcrOptions.defaults().withEnabled(false));
        var result = converter.convert(OcrFixtures.scan(temp.resolve("scan.pdf")), temp.resolve("result"), options);
        assertThat(Files.readString(result.markdown())).contains("![Страница 1]").doesNotContain("Hello мир");
        assertThat(result.warnings()).extracting(ConversionResult.Warning::code).containsExactly("NO_TEXT_LAYER");
    }

    /** Проверяет распознавание скана при обычном вызове API без передачи настроек OCR. */
    @Test void defaultsRecognizeScansWithoutExplicitOcrOptions() throws Exception {
        var calls = new AtomicInteger();
        var converter = new PdfMarkdownConverter((image, options) -> {
            calls.incrementAndGet();
            assertThat(options.enabled()).isTrue();
            return OcrFixtures.words();
        });
        var result = converter.convert(OcrFixtures.scan(temp.resolve("scan.pdf")), temp.resolve("result"));
        assertThat(ConversionOptions.defaults().ocr().enabled()).isTrue();
        assertThat(calls.get()).isEqualTo(1);
        assertThat(Files.readString(result.markdown())).contains("Hello мир");
        assertThat(result.warnings()).extracting(ConversionResult.Warning::code).containsExactly("OCR_APPLIED");
    }

    /** Проверяет Markdown из OCR, исходный скан и отсутствие временных файлов в результате. */
    @Test void enabledOcrAddsReadableTextAndSourceScan() throws Exception {
        var calls = new AtomicInteger();
        OcrEngine engine = (image, options) -> {
            calls.incrementAndGet();
            assertThat(ImageIO.read(image.toFile()).getWidth()).isEqualTo(2550);
            return OcrFixtures.words();
        };
        var result = new PdfMarkdownConverter(engine).convert(OcrFixtures.scan(temp.resolve("scan.pdf")), temp.resolve("result"), enabled());
        assertThat(calls.get()).isEqualTo(1);
        assertThat(Files.readString(result.markdown())).contains("Hello мир", "&lt;script&gt;", "[Исходный скан страницы 1]").doesNotContain("![Страница");
        assertThat(result.warnings()).extracting(ConversionResult.Warning::code).containsExactly("OCR_APPLIED");
        PdfAssertions.verifyAssets(result);
        try (var paths = Files.walk(result.directory())) { assertThat(paths).noneMatch(path -> path.getFileName().toString().startsWith(".ocr-")); }
    }

    /** Проверяет отсутствие дублирующего OCR у цифровой страницы с текстовым слоем. */
    @Test void digitalPagesSkipEnabledOcr() throws Exception {
        var result = new PdfMarkdownConverter(unexpectedEngine()).convert(PdfFixtures.mixed(temp.resolve("digital.pdf")), temp.resolve("result"), enabled());
        assertThat(Files.readString(result.markdown())).contains("# Readable document");
        assertThat(result.warnings()).isEmpty();
    }

    /** Проверяет, что текст за пределами CropBox не мешает запустить OCR видимой области. */
    @Test void textOutsideCropBoxDoesNotSkipOcr() throws Exception {
        var converter = new PdfMarkdownConverter((image, options) -> OcrFixtures.words());
        Path pdf = PdfFixtures.croppedText(temp.resolve("cropped.pdf"), 0, false);
        var result = converter.convert(pdf, temp.resolve("result"));
        assertThat(Files.readString(result.markdown())).contains("Hello мир").doesNotContain("Outside crop");
        assertThat(result.warnings()).extracting(ConversionResult.Warning::code).containsExactly("OCR_APPLIED");
    }

    /** Проверяет сохранение скана при успешном запуске OCR без найденных слов. */
    @Test void emptyRecognitionKeepsThePageImage() throws Exception {
        var converter = new PdfMarkdownConverter((image, options) -> List.of());
        var result = converter.convert(OcrFixtures.scan(temp.resolve("scan.pdf")), temp.resolve("result"), enabled());
        assertThat(Files.readString(result.markdown())).contains("![Страница 1]");
        assertThat(result.warnings()).extracting(ConversionResult.Warning::code).containsExactly("OCR_EMPTY", "NO_TEXT_LAYER");
    }

    /** Заменяет сомнительную транскрипцию снимком и объясняет причину в отчёте. */
    @Test void lowConfidenceRecognitionKeepsThePageImage() throws Exception {
        var engine = new OcrEngine() {
            /** Имитирует слова, которые движок считает ненадёжными в масштабе страницы. */
            @Override public List<Glyph> recognize(Path image, OcrOptions options) { return OcrFixtures.words(); }
            /** Передаёт оценку страницы основному конвейеру. */
            @Override public OcrPage recognizePage(Path image, OcrOptions options) {
                return new OcrPage(recognize(image, options), List.of(), List.of(), List.of(), true);
            }
        };
        var result = new PdfMarkdownConverter(engine).convert(OcrFixtures.scan(temp.resolve("scan.pdf")), temp.resolve("result"), enabled());
        assertThat(Files.readString(result.markdown())).contains("![Страница 1]").doesNotContain("Hello мир");
        assertThat(result.warnings()).extracting(ConversionResult.Warning::code).containsExactly("OCR_LOW_CONFIDENCE", "NO_TEXT_LAYER");
        PdfAssertions.verifyAssets(result);
    }

    /** Проверяет откат результата при ошибке встроенного OCR-движка. */
    @Test void engineFailureRollsBackPartialOutput() throws Exception {
        var converter = new PdfMarkdownConverter((image, options) -> {
            throw new ConversionException(ConversionException.Reason.OCR_FAILED, "Broken OCR model");
        });
        Path scan = OcrFixtures.scan(temp.resolve("scan.pdf"));
        assertThatThrownBy(() -> converter.convert(scan, temp.resolve("result"), enabled()))
                .isInstanceOfSatisfying(ConversionException.class, error -> assertThat(error.reason()).isEqualTo(ConversionException.Reason.OCR_FAILED));
        assertThat(temp.resolve("result")).doesNotExist();
        PdfAssertions.verifyNoStaging(temp);
    }

    /** Проверяет лимит пикселей OCR до вызова внешнего движка. */
    @Test void checksOcrPixelLimitBeforeStartingEngine() throws Exception {
        var options = new ConversionOptions("", true, true, 1, 1_000_000, 10, 100, 1_000_000, 144, enabled().ocr());
        Path scan = OcrFixtures.scan(temp.resolve("scan.pdf"));
        assertThatThrownBy(() -> new PdfMarkdownConverter(unexpectedEngine()).convert(scan, temp.resolve("result"), options))
                .isInstanceOfSatisfying(ConversionException.class, error -> assertThat(error.reason()).isEqualTo(ConversionException.Reason.LIMIT_EXCEEDED));
        PdfAssertions.verifyNoStaging(temp);
    }

    /** Проверяет сохранение настроек OCR при изменении пароля PDF. */
    @Test void passwordCopyPreservesOcrSettings() {
        var configured = new OcrOptions(true, "eng", 60, 300, 11, true);
        var options = ConversionOptions.defaults().withOcr(configured);
        assertThat(options.withPassword("secret").ocr()).isEqualTo(configured);
        assertThat(configured.withEnabled(false)).isEqualTo(new OcrOptions(false, "eng", 60, 300, 11, true));
        assertThat(OcrOptions.defaults().pageSegMode()).isEqualTo(3);
        var book = new OcrOptions(true, "rus+eng", 120, 250, 3, false, true);
        assertThat(book.withEnabled(false).bookLayout()).isTrue();
    }

    /** Возвращает включённый OCR без изменения остальных лимитов конвертации. */
    private ConversionOptions enabled() {
        return ConversionOptions.defaults().withOcr(new OcrOptions(true, "rus+eng", 10, 300));
    }

    /** Немедленно выявляет запрещённый или лишний вызов OCR из конвейера. */
    private OcrEngine unexpectedEngine() {
        return (image, options) -> { throw new AssertionError("OCR must not run for this conversion"); };
    }
}
