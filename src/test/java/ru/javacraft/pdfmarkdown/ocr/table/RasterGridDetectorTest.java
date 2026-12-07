package ru.javacraft.pdfmarkdown.ocr.table;

import org.junit.jupiter.api.Test;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.InterruptedIOException;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Проверяет реальные пересечения рамок и защиту от ложных сеток без запуска JNI. */
class RasterGridDetectorTest {
    /** Разделяет две таблицы одинаковой ширины, расположенные на разных участках страницы. */
    @Test void separatesDisjointTablesWithAlignedColumns() throws Exception {
        var image = blank();
        grid(image, 100);
        grid(image, 500);
        var grids = RasterGridDetector.detect(image);
        assertThat(grids).hasSize(2);
        assertThat(grids.get(0).columns()).hasSize(4);
        assertThat(grids.get(0).rows()).hasSize(4);
        assertThat(grids.get(0).box(72).bottom()).isLessThan(grids.get(1).box(72).top());
        image.flush();
    }

    /** Не превращает параллельные разделители и плотную фотографическую заливку в таблицу. */
    @Test void rejectsParallelRulesAndSolidRectangle() throws Exception {
        var image = blank();
        var graphics = image.createGraphics();
        graphics.setColor(Color.BLACK);
        for (int y = 100; y <= 400; y += 100) graphics.drawLine(50, y, 550, y);
        graphics.fillRect(50, 500, 500, 200);
        graphics.dispose();
        assertThat(RasterGridDetector.detect(image)).isEmpty();
        image.flush();
    }

    /** Отбрасывает решётчатую фотографию по заполнению внутренних областей, сохраняя поиск светлых таблиц. */
    @Test void rejectsGridWithDensePhotographicCells() throws Exception {
        var image = blank();
        grid(image, 100);
        var graphics = image.createGraphics();
        graphics.setColor(Color.BLACK);
        for (int x = 50; x < 500; x += 150) for (int y = 100; y < 340; y += 80) {
            graphics.fillRect(x + 8, y + 8, 134, 64);
        }
        graphics.dispose();
        assertThat(RasterGridDetector.detect(image)).isEmpty();
        image.flush();
    }

    /** Прерывает проход пикселей до запуска дорогостоящего OCR. */
    @Test void honorsThreadInterruption() {
        var image = blank();
        try {
            Thread.currentThread().interrupt();
            assertThatThrownBy(() -> RasterGridDetector.detect(image)).isInstanceOf(InterruptedIOException.class);
        } finally { Thread.interrupted(); image.flush(); }
    }

    /** Не теряет колонки под объединённой шапкой и соединяет наклонные фрагменты рамок. */
    @Test void detectsSlantedGridWithMergedHeader() throws Exception {
        var image = blank();
        var graphics = image.createGraphics();
        graphics.setColor(Color.BLACK);
        graphics.setStroke(new java.awt.BasicStroke(2));
        for (int x = 50; x <= 550; x += 50) {
            int top = x == 50 || x == 100 || x >= 500 ? 100 : (x < 250 ? 130 : 160);
            graphics.drawLine(x, top, x - 2, 500);
        }
        for (int y : new int[]{100, 200, 220, 340, 500}) graphics.drawLine(50, y, 550, y - 4);
        graphics.drawLine(100, 130, 500, 127);
        graphics.drawLine(250, 160, 500, 158);
        graphics.dispose();
        var grids = RasterGridDetector.detect(image);
        assertThat(grids).hasSize(1);
        assertThat(grids.get(0).columns()).hasSize(11);
        assertThat(grids.get(0).rows()).hasSize(5);
        image.flush();
    }

    /** Рисует замкнутую сетку с четырьмя границами по каждой оси. */
    private void grid(BufferedImage image, int top) {
        Graphics2D graphics = image.createGraphics();
        graphics.setColor(Color.BLACK);
        for (int x = 50; x <= 500; x += 150) graphics.drawLine(x, top, x, top + 240);
        for (int y = top; y <= top + 240; y += 80) graphics.drawLine(50, y, 500, y);
        graphics.dispose();
    }

    /** Создаёт светлый растр с ограниченным размером для проверок алгоритма. */
    private BufferedImage blank() {
        var image = new BufferedImage(600, 800, BufferedImage.TYPE_BYTE_GRAY);
        var graphics = image.createGraphics();
        graphics.setColor(Color.WHITE);
        graphics.fillRect(0, 0, 600, 800);
        graphics.dispose();
        return image;
    }
}
