package ru.javacraft.pdfmarkdown;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import ru.javacraft.pdfmarkdown.ocr.OcrOptions;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import java.nio.file.StandardCopyOption;
import org.apache.pdfbox.pdfparser.PDFStreamParser;
import org.apache.pdfbox.contentstream.operator.Operator;
import com.fasterxml.jackson.databind.ObjectMapper;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeFalse;

/** Проверяет русский растровый документ с обычной таблицей и поворотами таблицы внутри страницы. */
@DisabledIfSystemProperty(named = "pdf.ocr.integration.enabled", matches = "(?i)false")
class RotatedRussianTableOcrTest {
    private static final String SHA256 = "05e83589e46500b0791585ad6a495bafd09f49140145e9e25022fc028de42116";
    @TempDir static Path temp;
    private static ConversionResult result;
    private static String markdown;
    private static final List<String> CELLS = List.of("Наименование", "Количество", "Цена", "Сумма",
            "Бумага", "12", "450,00", "5400,00", "Папки", "30", "85,00", "2550,00",
            "Ручки", "24", "60,00", "1440,00", "Итого", "66", "9390,00");
    private static List<PageDiagnostic> diagnostics;

    /** Запускает настоящий встроенный OCR без ручного выбора языка, DPI или ориентации. */
    @BeforeAll static void convertScan() throws Exception {
        assumeFalse("false".equalsIgnoreCase(System.getProperty("pdf.ocr.rotated.enabled")));
        Path input = copyFixture();
        verifyScan(input);
        var options = ConversionOptions.defaults().withOcr(OcrOptions.defaults().withEnabled(true));
        result = new PdfMarkdownConverter().convert(input, temp.resolve("converted"), options);
        markdown = Files.readString(result.markdown());
        diagnostics = List.of(diagnose(1, 0), diagnose(2, 90), diagnose(3, 270));
        publishDiagnostics();
    }

    /** Подтверждает сохранение текста, таблиц и исходных снимков всех страниц. */
    @Test void recognizesUprightControlText() throws Exception {
        assertThat(result.pages()).isEqualTo(3);
        assertThat(result.tables()).isEqualTo(3);
        verifySurrounding(page(1));
        assertThat(diagnostics.get(0).missingCells()).isEmpty();
        PdfAssertions.verifyAssets(result);
        assertThat(result.warnings()).extracting(ConversionResult.Warning::code).containsOnly("OCR_APPLIED");
    }

    /** Подтверждает восстановление всех ячеек при автоматической коррекции повёрнутой таблицы. */
    @ParameterizedTest(name = "Table rotated on page {0}")
    @ValueSource(ints = {2, 3})
    void restoresCellsInRotatedTable(int number) {
        verifySurrounding(page(number));
        assertThat(diagnostics.get(number - 1).missingCells()).isEmpty();
        assertThat(diagnostics.get(number - 1).markdownTable()).isTrue();
    }

    /** Сохраняет строки, колонки и пустую итоговую ячейку контрольной таблицы. */
    @Test void restoresTableStructureInControl() {
        assertThat(diagnostics.get(0).recognizedCells()).isEqualTo(CELLS.size());
        assertThat(diagnostics.get(0).markdownTable()).isTrue();
        assertThat(result.tables()).isEqualTo(3);
    }

    /** Сверяет фактическую коррекцию каждой области с сохранённым поворотом скана. */
    @Test void reportsAutomaticOrientationAndGridDimensions() throws Exception {
        var report = new ObjectMapper().readTree(result.directory().resolve("conversion-report.json").toFile());
        int[] expected = {0, 90, 270};
        for (int index = 0; index < expected.length; index++) {
            var tables = report.get("ocrPages").get(index).get("tables");
            assertThat(tables.size()).isEqualTo(1);
            var table = tables.get(0);
            assertThat(table.get("clockwiseRotationDegrees").asInt()).isEqualTo(expected[index]);
            assertThat(table.get("rows").asInt()).isEqualTo(5);
            assertThat(table.get("columns").asInt()).isEqualTo(4);
        }
    }

    /** Проверяет полный контракт таблицы по умолчанию, включая повороты и пустую ячейку. */
    @ParameterizedTest(name = "Strict OCR table contract on page {0}")
    @ValueSource(ints = {1, 2, 3})
    void restoresEveryCellAndMarkdownTable(int number) {
        verifyTable(page(number));
    }

    /** Проверяет чтение горизонтального текста независимо от результата распознавания таблицы. */
    private static void verifySurrounding(String text) {
        assertThat(text).contains("Ведомость выдачи материалов", "Отдел снабжения", "Иванов Сергей",
                "Документ проверен", "Подпись получателя");
    }

    /** Проверяет текст вокруг таблицы, все названия и числа, а также реальные строки Markdown-таблицы. */
    private static void verifyTable(String text) {
        verifySurrounding(text);
        assertThat(text).contains(CELLS);
        assertThat(text).contains("| Наименование | Количество | Цена | Сумма |", "| --- | --- | --- | --- |",
                "| Бумага | 12 | 450,00 | 5400,00 |", "| Папки | 30 | 85,00 | 2550,00 |",
                "| Ручки | 24 | 60,00 | 1440,00 |", "| Итого | 66 |  | 9390,00 |");
    }

    /** Считает точные совпадения ячеек с границами слов, не засчитывая часть соседнего числа. */
    private static PageDiagnostic diagnose(int number, int angle) {
        String text = page(number);
        List<String> missing = CELLS.stream().filter(cell -> !containsCell(text, cell)).toList();
        boolean table = text.contains("| --- | --- | --- | --- |");
        return new PageDiagnostic(number, angle, CELLS.size(), CELLS.size() - missing.size(), missing, table);
    }

    /** Не считает 12 в составе 125 или 30 в аннотации поворота отдельной распознанной ячейкой. */
    private static boolean containsCell(String text, String cell) {
        return Pattern.compile("(?<![\\p{L}\\p{N}])" + Pattern.quote(cell) + "(?![\\p{L}\\p{N}])").matcher(text).find();
    }

    /** Оставляет читаемый результат и показатели качества после удаления временной папки JUnit. */
    private static void publishDiagnostics() throws Exception {
        Path output = Files.createDirectories(Path.of("target", "ocr-diagnostics", "rotated-russian-table"));
        Path assets = Files.createDirectories(output.resolve("assets"));
        Files.copy(result.markdown(), output.resolve("document.md"), StandardCopyOption.REPLACE_EXISTING);
        Files.copy(result.directory().resolve("conversion-report.json"), output.resolve("conversion-report.json"),
                StandardCopyOption.REPLACE_EXISTING);
        try (var files = Files.list(result.directory().resolve("assets"))) {
            for (Path file : files.toList()) Files.copy(file, assets.resolve(file.getFileName()), StandardCopyOption.REPLACE_EXISTING);
        }
        var report = Map.of("fixtureSha256", SHA256, "ocrMode", "automatic", "pages", diagnostics,
                "note", "Полный контракт восстановления таблиц проверяется по умолчанию.");
        new ObjectMapper().writerWithDefaultPrettyPrinter().writeValue(output.resolve("quality-report.json").toFile(), report);
    }

    /** Хранит наблюдаемые показатели отдельно от общего предупреждения OCR_APPLIED. */
    private record PageDiagnostic(int page, int tableRotationDegrees, int expectedCells, int recognizedCells,
                                  List<String> missingCells, boolean markdownTable) { }

    /** Выделяет одну страницу, чтобы слова контрольной страницы не скрывали ошибки повёрнутой таблицы. */
    private static String page(int number) {
        int start = markdown.indexOf("<a id=\"page-" + number + "\"></a>");
        int end = markdown.indexOf("<a id=\"page-" + (number + 1) + "\"></a>");
        return markdown.substring(start, end < 0 ? markdown.length() : end);
    }

    /** Копирует неизменяемый локальный скан, не обращаясь к сети или установленным программам. */
    private static Path copyFixture() throws Exception {
        try (var resource = RotatedRussianTableOcrTest.class.getResourceAsStream("/pdf/russian-table-rotated-scan.pdf")) {
            assertThat(resource).isNotNull();
            byte[] content = resource.readAllBytes();
            assertThat(HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content))).isEqualTo(SHA256);
            return Files.write(temp.resolve("scan.pdf"), content);
        }
    }

    /** Доказывает, что OCR получает растровый скан без текстового слоя и метаданных поворота. */
    private static void verifyScan(Path input) throws Exception {
        try (var document = PDDocument.load(input.toFile())) {
            assertThat(document.getNumberOfPages()).isEqualTo(3);
            assertThat(new PDFTextStripper().getText(document)).isBlank();
            for (var page : document.getPages()) {
                assertThat(page.getRotation()).isZero();
                assertThat(page.getResources().getXObjectNames()).hasSize(1);
                var parser = new PDFStreamParser(page);
                parser.parse();
                assertThat(parser.getTokens()).filteredOn(token -> token instanceof Operator)
                        .extracting(token -> ((Operator) token).getName()).doesNotContain("Tj", "TJ", "'", "\"");
            }
        }
    }
}
