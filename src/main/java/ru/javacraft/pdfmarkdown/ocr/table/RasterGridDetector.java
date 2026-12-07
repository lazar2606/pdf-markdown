package ru.javacraft.pdfmarkdown.ocr.table;

import ru.javacraft.pdfmarkdown.ocr.table.GridStrokes.Stroke;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/** Находит замкнутые растровые сетки по взаимным пересечениям горизонтальных и вертикальных рамок. */
public final class RasterGridDetector {
    /** Запрещает создание экземпляров детектора. */
    private RasterGridDetector() { }

    /** Ограничивает число сеток и число ячеек, оставляя неподдержанные области исходному OCR. */
    public static List<RasterGrid> detect(BufferedImage image) throws IOException {
        GridStrokes strokes = new GridStrokes(image);
        List<Stroke> horizontal = JoinedStrokes.join(strokes.find(false)), vertical = JoinedStrokes.join(strokes.find(true));
        List<RasterGrid> candidates = new ArrayList<>();
        for (Stroke seed : horizontal) {
            RasterGrid grid = grid(seed, horizontal, vertical, Math.max(6, Math.min(image.getWidth(), image.getHeight()) / 80));
            if (grid != null) candidates.add(grid);
        }
        return select(image, candidates);
    }

    /** Предпочитает полную сетку её фрагменту с меньшим числом колонок в объединённой шапке. */
    private static List<RasterGrid> select(BufferedImage image, List<RasterGrid> candidates) {
        List<RasterGrid> result = new ArrayList<>();
        candidates.sort(java.util.Comparator.comparingInt((RasterGrid grid) -> grid.columns().size() * grid.rows().size()).reversed());
        for (RasterGrid grid : candidates) {
            if (result.stream().anyMatch(old -> old.box(72).intersects(grid.box(72))) || !lightBackground(image, grid)) continue;
            result.add(grid);
            if (result.size() == 16) break;
        }
        return List.copyOf(result);
    }

    /** Отбрасывает решётки внутри тёмных фотографий до четырёх дополнительных проходов OCR. */
    private static boolean lightBackground(BufferedImage image, RasterGrid grid) {
        int left = grid.columns().get(0), right = grid.columns().get(grid.columns().size() - 1);
        int top = grid.rows().get(0), bottom = grid.rows().get(grid.rows().size() - 1);
        int samples = 0, dark = 0;
        boolean gray = image.getType() == BufferedImage.TYPE_BYTE_GRAY;
        for (int y = top; y <= bottom; y += 3) for (int x = left; x <= right; x += 3) {
            int value = gray ? image.getRaster().getSample(x, y, 0) : image.getRGB(x, y) & 255;
            if (value < 150) dark++;
            samples++;
        }
        return samples > 0 && dark < samples * .2;
    }

    /** Требует внешнюю рамку и несколько колонок, допуская объединённую многоуровневую шапку. */
    private static RasterGrid grid(Stroke seed, List<Stroke> horizontal, List<Stroke> vertical, int tolerance) {
        List<Stroke> columns = vertical.stream().filter(line -> line.position() >= seed.start() - tolerance
                && line.position() <= seed.end() + tolerance && line.start() <= seed.position() + tolerance
                && line.end() >= seed.position() - tolerance).sorted(java.util.Comparator.comparingInt(Stroke::position)).toList();
        if (columns.size() < 3 || columns.size() > 65) return null;
        Stroke left = columns.get(0), right = columns.get(columns.size() - 1);
        int top = Math.max(left.start(), right.start()), bottom = Math.min(left.end(), right.end());
        List<Integer> rows = horizontal.stream().filter(line -> line.position() >= top - tolerance && line.position() <= bottom + tolerance
                && Math.abs(line.start() - seed.start()) <= tolerance && Math.abs(line.end() - seed.end()) <= tolerance)
                .map(Stroke::position).distinct().sorted().toList();
        List<Integer> xs = columns.stream().map(Stroke::position).distinct().sorted().toList();
        if (xs.size() < 3 || rows.size() < 3 || rows.size() > 257 || (rows.size() - 1) * (xs.size() - 1) > 1024) return null;
        if (Math.abs(left.position() - seed.start()) > tolerance || Math.abs(right.position() - seed.end()) > tolerance) return null;
        return new RasterGrid(xs, rows);
    }
}
