package ru.javacraft.pdfmarkdown;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledIfSystemProperty;
import ru.javacraft.pdfmarkdown.ocr.OcrMonitor;
import static org.assertj.core.api.Assertions.*;

@DisabledIfSystemProperty(named = "pdf.ocr.integration.enabled", matches = "(?i)false")
class OcrMonitorTest {
    /** Проверяет deadline нативного монитора без фонового процесса или зависшего потока. */
    @Test void detectsExpiredDeadline() throws Exception {
        try (var monitor = new OcrMonitor(1)) {
            Thread.sleep(10);
            assertThatThrownBy(() -> monitor.verify(-1)).isInstanceOf(ConversionException.class).hasMessageContaining("timed out");
        }
    }

    /** Проверяет отмену OCR и сохранение флага прерывания вызывающего потока. */
    @Test void preservesInterruptFlag() {
        try (var monitor = new OcrMonitor(10_000)) {
            Thread.currentThread().interrupt();
            assertThatThrownBy(() -> monitor.verify(-1)).isInstanceOf(ConversionException.class).hasMessageContaining("interrupted");
            assertThat(Thread.currentThread().isInterrupted()).isTrue();
        } finally {
            Thread.interrupted();
        }
    }
}
