package ru.javacraft.pdfmarkdown.cli;

import org.junit.jupiter.api.Test;
import java.nio.file.Path;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Проверяет автоматический режим пользовательского CLI без запуска распознавания. */
class CliAutomaticOptionsTest {
    /** Папка моделей сама по себе сохраняет автоматический выбор разметки. */
    @Test void tessdataDirectoryDoesNotDisableAutomaticSelection() {
        var options = CliArguments.parse(new String[]{"convert", "input.pdf", "output", "--ocr-tessdata=models"}).options().ocr();
        assertThat(options.automatic()).isTrue();
        assertThat(options.tessdataDirectory()).isEqualTo(Path.of("models").toAbsolutePath());
    }

    /** Отклоняет имена файлов и пути в кодах языков даже при подключении внешних моделей. */
    @Test void rejectsPathAsLanguageCode() {
        assertThatThrownBy(() -> CliArguments.parse(new String[]{"convert", "input.pdf", "output",
                "--ocr-tessdata=models", "--ocr-language=../eng"})).isInstanceOf(IllegalArgumentException.class);
    }

    /** Включает OCR и автоматический анализ без единого дополнительного флага. */
    @Test void enablesOcrByDefault() {
        var options = CliArguments.parse(new String[]{"convert", "input.pdf", "output"}).options().ocr();
        assertThat(options.enabled()).isTrue();
        assertThat(options.automatic()).isTrue();
        assertThat(options.denoise()).isFalse();
        assertThat(options.bookLayout()).isFalse();
    }

    /** Одного включения OCR достаточно для выбора обработки по содержимому. */
    @Test void enablesAutomaticSelectionWithOnlyOcrFlag() {
        var options = CliArguments.parse(new String[]{"convert", "input.pdf", "output", "--ocr=true"}).options().ocr();
        assertThat(options.enabled()).isTrue();
        assertThat(options.automatic()).isTrue();
    }

    /** Изменение ограничения времени не вынуждает пользователя выбирать настройки качества. */
    @Test void timeoutDoesNotDisableAutomaticSelection() {
        var options = CliArguments.parse(new String[]{"convert", "input.pdf", "output", "--ocr", "--ocr-timeout=60"}).options().ocr();
        assertThat(options.automatic()).isTrue();
        assertThat(options.timeoutSeconds()).isEqualTo(60);
    }

    /** Сохраняет прежнее поведение явно настроенных команд вместо молчаливой замены их параметров. */
    @Test void preservesExplicitLegacyOverrides() {
        var options = CliArguments.parse(new String[]{"convert", "input.pdf", "output", "--ocr", "--ocr-psm=11"}).options().ocr();
        assertThat(options.automatic()).isFalse();
        assertThat(options.pageSegMode()).isEqualTo(11);
        assertThat(options.dpi()).isEqualTo(300);
    }

    /** Выбирает отсутствие лимита по умолчанию и принимает явный лимит без изменения автоматического OCR. */
    @Test void supportsOptionalPageLimitWithoutChangingOcrMode() {
        var defaults = CliArguments.parse(new String[]{"convert", "input.pdf", "output"}).options();
        var bounded = CliArguments.parse(new String[]{"convert", "input.pdf", "output", "--max-pages=750"}).options();
        var unlimited = CliArguments.parse(new String[]{"convert", "input.pdf", "output", "--max-pages=750", "--max-pages=0"}).options();
        assertThat(defaults.maxPages()).isZero();
        assertThat(bounded.maxPages()).isEqualTo(750);
        assertThat(unlimited.maxPages()).isZero();
        assertThat(bounded.ocr().automatic()).isTrue();
        assertThat(bounded.maxInputBytes()).isEqualTo(defaults.maxInputBytes());
    }

    /** Не принимает опечатки, отрицательный лимит и переполнение числа страниц. */
    @Test void rejectsInvalidPageLimits() {
        for (String value : new String[]{"-1", "", "unlimited", "2147483648"})
            assertThatThrownBy(() -> CliArguments.parse(new String[]{"convert", "input.pdf", "output", "--max-pages=" + value}))
                    .isInstanceOf(IllegalArgumentException.class);
    }
}
