package ru.javacraft.pdfmarkdown.extraction;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import technology.tabula.Cell;
import technology.tabula.Rectangle;
import technology.tabula.Ruling;
import technology.tabula.extractors.SpreadsheetExtractionAlgorithm;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;
import static ru.javacraft.pdfmarkdown.model.Layout.*;

public final class TableExtractor {
    /** Создаёт извлекатель таблиц с рамками и опциональным анализом выравнивания. */
    public TableExtractor() { }

    /** Извлекает таблицы, оставляя управление временем жизни документа вызывающему коду. */
    public List<TableBlock> extract(PDDocument document, int pageNumber, List<Line> lines, boolean borderless) {
        return extract(document.getPage(pageNumber - 1), lines, borderless);
    }

    /** Ограничивает внутреннее извлечение текста Tabula выбранной страницей. */
    public List<TableBlock> extract(PDPage source, List<Line> lines, boolean borderless) {
        try {
            PageGraphics graphics = new PageGraphics(source);
            graphics.processPage(source);
            return extract(graphics, lines, List.of(), borderless).tables();
        } catch (IOException error) {
            throw new UncheckedIOException(error);
        }
    }

    /** Использует границы таблиц из графики и символы из общего текстового слоя. */
    public Result extract(PageGraphics graphics, List<Line> lines, List<Link> links, boolean borderless) {
        List<Cell> cells = cells(graphics.rulings());
        List<Box> areas = SpreadsheetExtractionAlgorithm.findSpreadsheetsFromCells(cells).stream()
                .map(TableExtractor::box).toList();
        List<Box> boxes = cells.stream().map(TableExtractor::box).toList();
        List<Glyph> glyphs = lines.stream().flatMap(line -> line.glyphs().stream()).toList();
        List<TableBlock> result = new ArrayList<>();
        List<Box> unconfirmed = new ArrayList<>();
        for (Box area : areas) addRuledTable(area, areas, boxes, glyphs, links, result, unconfirmed);
        if (borderless) new BorderlessTableDetector().detect(lines, result, unconfirmed, links);
        return new Result(List.copyOf(result), !unconfirmed.isEmpty());
    }

    /** Ищет замкнутые ячейки с помощью геометрии Tabula. */
    private List<Cell> cells(List<Ruling> rulings) {
        List<Ruling> horizontal = new ArrayList<>(), vertical = new ArrayList<>();
        for (Ruling ruling : rulings) {
            if (ruling.horizontal()) horizontal.add(ruling);
            else if (ruling.vertical()) vertical.add(ruling);
        }
        return SpreadsheetExtractionAlgorithm.findCells(Ruling.collapseOrientedRulings(horizontal),
                Ruling.collapseOrientedRulings(vertical));
    }

    /** Сохраняет спорную область текстом и не даёт второму детектору её повторно захватить. */
    private void addRuledTable(Box area, List<Box> areas, List<Box> cells, List<Glyph> glyphs, List<Link> links,
                               List<TableBlock> result, List<Box> unconfirmed) {
        List<Box> within = cells.stream().filter(area::intersects).toList();
        if (within.size() < 2 || glyphs.stream().noneMatch(glyph -> area.containsCenter(glyph.box()))) return;
        RuledGrid grid = RuledGrid.from(within);
        if (grid == null || areas.stream().anyMatch(other -> other != area && other.intersects(area))) {
            unconfirmed.add(area);
            return;
        }
        grid.addGlyphs(glyphs);
        TableBlock table = grid.render(links);
        if (table != null) result.add(table);
    }

    /** Переводит прямоугольник Tabula в координаты общего конвейера. */
    private static Box box(Rectangle rectangle) {
        return new Box(rectangle.getLeft(), rectangle.getTop(), rectangle.getRight(), rectangle.getBottom());
    }

    public record Result(List<TableBlock> tables, boolean unconfirmedGrid) { }
}
