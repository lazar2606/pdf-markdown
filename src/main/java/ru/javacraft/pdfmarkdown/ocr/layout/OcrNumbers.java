package ru.javacraft.pdfmarkdown.ocr.layout;

import java.util.regex.Pattern;

/** Распознаёт числа, записанные как отдельные слова OCR. */
final class OcrNumbers {
    private static final Pattern VALUE = Pattern.compile(
            "(?U)[^\\p{L}\\p{N}\\s]*\\h*\\d+(?:\\h+\\d{3})*(?:[.,]\\d+)*\\h*[^\\p{L}\\p{N}\\s]*");

    /** Запрещает создание экземпляров. */
    private OcrNumbers() { }

    /** Допускает знаки валют и разделители, сохраняя исходное написание. */
    static boolean isValue(String text) { return VALUE.matcher(text).matches(); }
}
