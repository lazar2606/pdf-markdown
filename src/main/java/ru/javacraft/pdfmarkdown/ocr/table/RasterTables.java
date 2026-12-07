package ru.javacraft.pdfmarkdown.ocr.table;

import ru.javacraft.pdfmarkdown.model.Layout.TableBlock;
import ru.javacraft.pdfmarkdown.ocr.OcrEngine;
import ru.javacraft.pdfmarkdown.ocr.OcrOptions;
import ru.javacraft.pdfmarkdown.model.Layout.Box;
import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Восстанавливает таблицы до общего OCR и маскирует только успешно прочитанные области. */
public final class RasterTables {
    /** Запрещает создание экземпляров конвейера. */
    private RasterTables() { }

    /** Оставляет исходный файл нетронутым, если ни одна сетка не подтверждена распознаванием. */
    public static Result recognize(Path path, OcrOptions options, OcrEngine engine) throws IOException {
        if (!options.enabled()) return new Result(List.of(), List.of());
        BufferedImage image = ImageIO.read(path.toFile());
        if (image == null) throw new IOException("Cannot inspect table raster");
        try { return recognize(image, path, options, engine); }
        finally { image.flush(); }
    }

    /** Обрабатывает ограниченный набор сеток и сохраняет маску только во временном входе OCR. */
    private static Result recognize(BufferedImage image, Path path, OcrOptions options, OcrEngine engine) throws IOException {
        List<TableBlock> tables = new ArrayList<>();
        List<Orientation> orientations = new ArrayList<>();
        GridRecognizer recognizer = new GridRecognizer(engine, options);
        for (RasterGrid grid : RasterGridDetector.detect(image)) {
            GridRecognizer.Recognition result = recognizer.recognize(image, grid, path.getParent(), tables.size());
            if (result == null) continue;
            tables.add(result.table());
            orientations.add(result.orientation());
            mask(image, grid);
        }
        if (!tables.isEmpty() && !ImageIO.write(image, "png", path.toFile())) throw new IOException("PNG encoder unavailable");
        return new Result(tables, orientations);
    }

    /** Удаляет таблицу из входа общего OCR, предотвращая повторный вывод её текста или неверных символов. */
    private static void mask(BufferedImage image, RasterGrid grid) {
        Graphics2D graphics = image.createGraphics();
        graphics.setColor(Color.WHITE);
        Box box = grid.box(72);
        graphics.fillRect((int) box.left() - 4, (int) box.top() - 4, (int) box.width() + 9, (int) box.height() + 9);
        graphics.dispose();
    }

    public record Result(List<TableBlock> tables, List<Orientation> orientations) {
        /** Фиксирует результаты до удаления временных файлов страницы. */
        public Result { tables = List.copyOf(tables); orientations = List.copyOf(orientations); }
    }
    /** Сохраняет направление коррекции, размер сетки и оценку движка для отчёта страницы. */
    public record Orientation(Box region, int clockwiseRotationDegrees, int rows, int columns, double confidence, OcrOptions settings) { }
}
