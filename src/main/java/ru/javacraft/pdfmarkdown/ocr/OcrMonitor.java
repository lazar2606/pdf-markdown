package ru.javacraft.pdfmarkdown.ocr;

import org.bytedeco.tesseract.ETEXT_DESC;
import ru.javacraft.pdfmarkdown.ConversionException;
import static ru.javacraft.pdfmarkdown.ConversionException.Reason.OCR_FAILED;

/** Владеет нативным монитором времени и отмены распознавания. */
public final class OcrMonitor implements AutoCloseable {
    private final ETEXT_DESC value = new ETEXT_DESC();
    private final Thread owner = Thread.currentThread();
    private final OcrCancellation cancellation = new OcrCancellation(owner);

    /** Настраивает кооперативный deadline нативного движка в миллисекундах. */
    public OcrMonitor(int milliseconds) {
        value.set_deadline_msecs(milliseconds);
        value.cancel(cancellation);
    }

    /** Возвращает монитор, действительный до конца текущего распознавания. */
    public ETEXT_DESC value() { return value; }

    /** Отличает отмену и тайм-аут от обычной ошибки распознавания. */
    public void verify(int status) throws ConversionException {
        if (owner.isInterrupted()) throw new ConversionException(OCR_FAILED, "OCR was interrupted");
        if (status == 0) return;
        if (value.deadline_exceeded()) throw new ConversionException(OCR_FAILED, "OCR timed out");
        throw new ConversionException(OCR_FAILED, "Embedded OCR recognition failed");
    }

    /** Освобождает callback после того, как нативный монитор перестал его использовать. */
    @Override public void close() {
        value.close();
        cancellation.close();
    }
}
