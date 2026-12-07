package ru.javacraft.pdfmarkdown.ocr.table;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.List;
import java.io.IOException;
import ru.javacraft.pdfmarkdown.ocr.table.GridStrokes.Stroke;

/** Готовит отдельную таблицу для OCR, сохраняя координаты всех пустых и непустых ячеек. */
final class GridImage {
    private final BufferedImage image;
    private final List<Integer> columns;
    private final List<Integer> rows;
    private final List<Stroke> horizontalRules;
    private final List<Stroke> verticalRules;

    /** Копирует область с белым полем и удаляет только линии, не затрагивая исходный скан. */
    GridImage(BufferedImage source, RasterGrid grid, int dpi) throws IOException {
        int pad = Math.max(12, dpi / 10), left = grid.columns().get(0), top = grid.rows().get(0);
        image = crop(source, grid, pad);
        columns = grid.columns().stream().map(x -> x - left + pad).toList();
        rows = grid.rows().stream().map(y -> y - top + pad).toList();
        GridStrokes strokes = new GridStrokes(image);
        List<Stroke> horizontal = strokes.find(false), vertical = strokes.find(true);
        horizontalRules = JoinedStrokes.join(horizontal); verticalRules = JoinedStrokes.join(vertical);
        Graphics2D graphics = image.createGraphics();
        try { erase(graphics, horizontal, vertical); } finally { graphics.dispose(); }
    }

    /** Копирует область таблицы и белое поле, не изменяя исходные пиксели страницы. */
    private static BufferedImage crop(BufferedImage source, RasterGrid grid, int pad) {
        int left = grid.columns().get(0), top = grid.rows().get(0);
        int width = grid.columns().get(grid.columns().size() - 1) - left + 1;
        int height = grid.rows().get(grid.rows().size() - 1) - top + 1;
        BufferedImage result = new BufferedImage(width + pad * 2, height + pad * 2, BufferedImage.TYPE_BYTE_GRAY);
        Graphics2D graphics = result.createGraphics();
        try {
            graphics.setColor(Color.WHITE);
            graphics.fillRect(0, 0, result.getWidth(), result.getHeight());
            graphics.drawImage(source, pad, pad, pad + width, pad + height, left, top, left + width, top + height, null);
        } finally { graphics.dispose(); }
        return result;
    }

    /** Закрашивает рамки перед распознаванием, не меняя положения слов внутри ячеек. */
    private void erase(Graphics2D graphics, List<Stroke> horizontal, List<Stroke> vertical) {
        graphics.setColor(Color.WHITE);
        eraseStrokes(graphics, horizontal, false);
        eraseStrokes(graphics, vertical, true);
    }

    /** Стирает реальные фрагменты рамок, сохраняя текст внутри объединённых ячеек. */
    private void eraseStrokes(Graphics2D graphics, List<Stroke> lines, boolean vertical) {
        int minimum = Math.max(40, (vertical ? image.getHeight() : image.getWidth()) / 4);
        for (List<Stroke> component : JoinedStrokes.components(lines)) {
            Stroke rule = JoinedStrokes.summary(component);
            if (rule.end() - rule.start() < minimum) continue;
            for (Stroke line : component) eraseLine(graphics, line, vertical);
        }
    }

    /** Отделяет собственный заголовок колонки от расположенного выше общего заголовка группы. */
    int headerTop(int turn, int left, int top, int right, int bottom) {
        List<Stroke> rules = turn % 2 == 0 ? horizontalRules : verticalRules;
        int result = top;
        for (Stroke original : rules) {
            Stroke line = rotatedRule(original, turn);
            if (line.position() > top + 5 && line.position() < bottom - 5
                    && line.start() <= left + 15 && line.end() >= right - 15)
                result = Math.max(result, line.position());
        }
        return result;
    }

    /** Переводит горизонтальную рамку в координаты выбранного поворота таблицы. */
    private Stroke rotatedRule(Stroke line, int turn) {
        int position = turn < 2 ? line.position()
                : (turn == 2 ? image.getHeight() : image.getWidth()) - line.position();
        boolean reversed = turn == 1 || turn == 2;
        int width = turn % 2 == 0 ? image.getWidth() : image.getHeight();
        return new Stroke(position, reversed ? width - line.end() : line.start(),
                reversed ? width - line.start() : line.end(), line.thickness());
    }

    /** Не стирает короткие штрихи букв рядом с рамкой ячейки. */
    private void eraseLine(Graphics2D graphics, Stroke line, boolean vertical) {
        int position = line.position() - line.thickness() - 1, length = line.end() - line.start() + 3;
        if (vertical) graphics.fillRect(position, line.start() - 1, line.thickness() + 3, length);
        else graphics.fillRect(line.start() - 1, position, length, line.thickness() + 3);
    }

    /** Поворачивает область на точное число четвертей по часовой стрелке без интерполяции. */
    BufferedImage rotated(int turn) {
        int width = image.getWidth(), height = image.getHeight();
        BufferedImage result = new BufferedImage(turn % 2 == 0 ? width : height,
                turn % 2 == 0 ? height : width, BufferedImage.TYPE_BYTE_GRAY);
        Graphics2D graphics = result.createGraphics();
        if (turn == 1) { graphics.translate(height, 0); graphics.rotate(Math.PI / 2); }
        if (turn == 2) { graphics.translate(width, height); graphics.rotate(Math.PI); }
        if (turn == 3) { graphics.translate(0, width); graphics.rotate(-Math.PI / 2); }
        graphics.drawImage(image, 0, 0, null);
        graphics.dispose();
        return result;
    }

    /** Возвращает границы колонок или строк в системе координат выбранного поворота. */
    List<Integer> boundaries(int turn, boolean xAxis) {
        List<Integer> values = turn % 2 == 0 ? (xAxis ? columns : rows) : (xAxis ? rows : columns);
        boolean reverse = xAxis ? turn == 1 || turn == 2 : turn == 2 || turn == 3;
        int size = turn % 2 == 0 ? (xAxis ? image.getWidth() : image.getHeight())
                : (xAxis ? image.getHeight() : image.getWidth());
        return values.stream().map(value -> reverse ? size - value : value).sorted().toList();
    }

    /** Освобождает растровую копию после выбора ориентации. */
    void close() { image.flush(); }
}
