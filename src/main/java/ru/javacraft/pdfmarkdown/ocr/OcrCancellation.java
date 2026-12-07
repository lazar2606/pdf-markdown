package ru.javacraft.pdfmarkdown.ocr;

import org.bytedeco.javacpp.Pointer;
import org.bytedeco.tesseract.CANCEL_FUNC;

/** Передаёт нативному движку сигнал прерывания вызвавшего Java-потока. */
final class OcrCancellation extends CANCEL_FUNC {
    private final Thread owner;

    /** Сохраняет поток до входа в native-код, где callback может выполняться другим потоком. */
    OcrCancellation(Thread owner) { this.owner = owner; }

    /** Просит Tesseract остановить распознавание, не сбрасывая флаг прерывания Java. */
    @Override public boolean call(Pointer context, int words) { return owner.isInterrupted(); }
}
