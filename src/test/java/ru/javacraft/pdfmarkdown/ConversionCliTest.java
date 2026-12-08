package ru.javacraft.pdfmarkdown;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import ru.javacraft.pdfmarkdown.cli.ConversionCli;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import static org.assertj.core.api.Assertions.assertThat;

class ConversionCliTest {
    @TempDir Path temp;

    /** Проверяет справку при пустой командной строке и явном флаге помощи. */
    @Test void printsHelpWithoutStartingAnyService() {
        var empty = run();
        var help = run("--help");
        assertThat(empty.code()).isZero();
        assertThat(help.code()).isZero();
        assertThat(empty.output()).contains("Usage:", "convert <input.pdf>").isEqualTo(help.output());
        assertThat(empty.errors()).isEmpty();
    }

    /** Проверяет, что неизвестная команда не запускает конвертацию. */
    @Test void rejectsUnknownCommandAndMissingArguments() throws Exception {
        Path input = PdfFixtures.mixed(temp.resolve("input.pdf"));
        Path output = temp.resolve("result");
        var unknown = run("serve", input.toString(), output.toString());
        assertThat(unknown.code()).isEqualTo(2);
        assertThat(unknown.errors()).contains("Expected: convert");
        assertThat(output).doesNotExist();
        assertThat(run("convert").code()).isEqualTo(2);
    }

    /** Проверяет создание результата и вывод статистики CLI. */
    @Test void convertsPdfIntoMarkdownDirectory() throws Exception {
        Path input = PdfFixtures.mixed(temp.resolve("input.pdf"));
        Path output = temp.resolve("result");
        var result = run("convert", input.toString(), output.toString());
        assertThat(result.code()).isZero();
        assertThat(result.output()).contains("Markdown:", "Pages: 1; tables: 1; images: 1; warnings: 0");
        assertThat(result.errors()).isEmpty();
        assertThat(output.resolve("document.md")).isRegularFile();
        assertThat(output.resolve("conversion-report.json")).isRegularFile();
    }

    /** Проверяет ненулевой код и очистку результата при повреждённом PDF. */
    @Test void reportsConversionFailure() throws Exception {
        Path input = Files.writeString(temp.resolve("bad.pdf"), "not a PDF");
        Path output = temp.resolve("result");
        var result = run("convert", input.toString(), output.toString());
        assertThat(result.code()).isEqualTo(1);
        assertThat(result.errors()).contains("Conversion failed: " + ConversionException.class.getName() + ": Cannot read PDF");
        assertThat(output).doesNotExist();
        PdfAssertions.verifyNoStaging(temp);
    }

    /** Проверяет явное отключение OCR без загрузки встроенного движка. */
    @Test void explicitFalseSkipsTesseract() throws Exception {
        Path input = OcrFixtures.scan(temp.resolve("scan.pdf"));
        Path output = temp.resolve("result");
        var result = run("convert", input.toString(), output.toString(), "--ocr=false");
        assertThat(result.code()).isZero();
        assertThat(result.errors()).contains("NO_TEXT_LAYER").doesNotContain("OCR_FAILED");
    }

    /** Проверяет, что последний переключатель отключения отменяет ранее включённый OCR. */
    @Test void noOcrAliasOverridesEarlierFlag() throws Exception {
        Path input = OcrFixtures.scan(temp.resolve("scan.pdf"));
        var result = run("convert", input.toString(), temp.resolve("result").toString(), "--ocr", "--no-ocr");
        assertThat(result.code()).isZero();
    }

    /** Проверяет отсутствие внешней программы в интерфейсе встроенного OCR. */
    @Test void rejectsExternalExecutableFlag() {
        var result = run("convert", "input.pdf", "output", "--tesseract=external-program");
        assertThat(result.code()).isEqualTo(2);
        assertThat(result.errors()).contains("Unknown flag: --tesseract");
    }

    /** Проверяет опечатки переключателя, диапазоны параметров и неизвестные флаги. */
    @ParameterizedTest
    @ValueSource(strings = {"--ocr=maybe", "--ocr-timeout=0", "--ocr-dpi=301", "--ocr-language=", "--ocr-language=deu",
            "--ocr-psm=0", "--ocr-psm=1", "--ocr-psm=2", "--ocr-psm=12", "--ocr-psm=xyz", "--ocr-denoise=maybe", "--ocr-tessdata=",
            "--ocr-book=maybe", "--unknown=true", "--max-pages=-1", "--max-pages=", "--max-pages=abc", "--max-pages=2147483648"})
    void rejectsInvalidOcrFlags(String flag) {
        var result = run("convert", "input.pdf", "output", flag);
        assertThat(result.code()).isEqualTo(2);
        assertThat(result.errors()).contains("Invalid arguments:");
    }

    /** Проверяет разбор настроек разметки и шумоподавления без включения самого OCR. */
    @Test void acceptsExplicitLayoutAndDenoising() throws Exception {
        Path input = OcrFixtures.scan(temp.resolve("scan.pdf"));
        var result = run("convert", input.toString(), temp.resolve("result").toString(),
                "--ocr=false", "--ocr-psm=11", "--ocr-denoise=true", "--ocr-language=eng");
        assertThat(result.code()).isZero();
        assertThat(result.errors()).contains("NO_TEXT_LAYER");
    }

    /** Не допускает книжной разметки с режимом, который не находит изображения и абзацы страницы. */
    @Test void rejectsBookModeWithSparseSegmentation() {
        var result = run("convert", "input.pdf", "output", "--ocr-book=true", "--ocr-psm=11");
        assertThat(result.code()).isEqualTo(2);
        assertThat(result.errors()).contains("Book layout requires OCR PSM 3");
    }

    /** Возвращает контролируемый отказ при явном лимите и принимает тот же PDF после его отключения. */
    @Test void canDisablePreviouslyConfiguredPageLimit() throws Exception {
        Path input = LargePdfFixtures.text(temp.resolve("three.pdf"), 3);
        Path output = temp.resolve("limited");
        var rejected = run("convert", input.toString(), output.toString(), "--max-pages=2");
        assertThat(rejected.code()).isEqualTo(1);
        assertThat(rejected.errors()).contains("PDF exceeds page limit (2)");
        assertThat(output).doesNotExist();
        PdfAssertions.verifyNoStaging(temp);
        var accepted = run("convert", input.toString(), temp.resolve("unlimited").toString(), "--max-pages=0");
        assertThat(accepted.code()).isZero();
        assertThat(accepted.output()).contains("Pages: 3;");
    }

    /** Запускает обработчик CLI с независимыми потоками для проверки сообщений. */
    private Invocation run(String... args) {
        var output = new ByteArrayOutputStream();
        var errors = new ByteArrayOutputStream();
        try (var stdout = new PrintStream(output, true, StandardCharsets.UTF_8);
             var stderr = new PrintStream(errors, true, StandardCharsets.UTF_8)) {
            int code = ConversionCli.run(args, stdout, stderr);
            return new Invocation(code, output.toString(StandardCharsets.UTF_8), errors.toString(StandardCharsets.UTF_8));
        }
    }

    private record Invocation(int code, String output, String errors) { }
}
