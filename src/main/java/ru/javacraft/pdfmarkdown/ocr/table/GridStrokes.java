package ru.javacraft.pdfmarkdown.ocr.table;

import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.io.InterruptedIOException;

/** Выделяет тонкие длинные штрихи, не принимая сплошную тёмную заливку за набор линий. */
final class GridStrokes {
    private final int width;
    private final int height;
    private final byte[] ink;
    private final int minimum;

    /** Читает яркость один раз, чтобы поиск обеих осей не декодировал пиксели повторно. */
    GridStrokes(BufferedImage image) {
        width = image.getWidth();
        height = image.getHeight();
        ink = new byte[width * height];
        minimum = Math.max(40, Math.min(width, height) / 24);
        boolean gray = image.getType() == BufferedImage.TYPE_BYTE_GRAY;
        for (int y = 0; y < height; y++) for (int x = 0; x < width; x++) {
            int value = gray ? image.getRaster().getSample(x, y, 0) : image.getRGB(x, y) & 255;
            ink[y * width + x] = (byte) (value < 150 ? 1 : 0);
        }
    }

    /** Возвращает штрихи выбранного направления с ограничением толщины и поддержкой прерывания. */
    List<Stroke> find(boolean vertical) throws InterruptedIOException {
        List<Stroke> found = new ArrayList<>();
        int axes = vertical ? width : height;
        for (int position = 0; position < axes; position++) {
            if (Thread.currentThread().isInterrupted()) throw new InterruptedIOException("Table detection interrupted");
            scan(found, position, vertical);
        }
        int maximum = Math.max(6, Math.min(width, height) / 120);
        return found.stream().filter(line -> line.thickness() <= maximum).toList();
    }

    /** Допускает разрыв до двух пикселей внутри рамки после сжатия или растеризации. */
    private void scan(List<Stroke> found, int position, boolean vertical) {
        int start = -1, last = -1;
        int length = vertical ? height : width;
        for (int offset = 0; offset <= length; offset++) {
            boolean dark = offset < length && ink[vertical ? offset * width + position : position * width + offset] != 0;
            if (dark) {
                if (start < 0) start = offset;
                last = offset;
            } else if (start >= 0 && (offset - last > 2 || offset == length)) {
                if (last - start >= minimum) merge(found, new Stroke(position, start, last, 1));
                start = -1;
            }
        }
    }

    /** Соединяет соседние пиксельные полосы одной линии, сохраняя её реальную толщину. */
    private void merge(List<Stroke> lines, Stroke next) {
        for (int index = lines.size() - 1; index >= 0; index--) {
            Stroke previous = lines.get(index);
            if (next.position() - previous.position() > previous.thickness() + 1) break;
            if (next.position() - previous.position() <= previous.thickness()
                    && Math.abs(next.start() - previous.start()) <= 3 && Math.abs(next.end() - previous.end()) <= 3) {
                int thickness = previous.thickness() + 1;
                lines.set(index, new Stroke(next.position(), Math.min(previous.start(), next.start()),
                        Math.max(previous.end(), next.end()), thickness));
                return;
            }
        }
        lines.add(next);
    }

    record Stroke(int position, int start, int end, int thickness) { }
}
