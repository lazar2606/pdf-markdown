package ru.javacraft.pdfmarkdown.extraction;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import technology.tabula.ObjectExtractor;
import technology.tabula.Page;
import technology.tabula.Table;
import technology.tabula.extractors.SpreadsheetExtractionAlgorithm;
import ru.javacraft.pdfmarkdown.render.TableRenderer;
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
        try (ObjectExtractor extractor = new ObjectExtractor(new SinglePageDocument(source))) {
            Page page = extractor.extract(1);
            List<TableBlock> result = new ArrayList<>();
            for (Table table : new SpreadsheetExtractionAlgorithm().extract(page)) addRuledTable(table, result);
            if (borderless) new BorderlessTableDetector().detect(lines, result);
            return result;
        } catch (IOException error) {
            throw new UncheckedIOException(error);
        }
    }

    /** Преобразует непустую таблицу Tabula и отмечает неоднозначные ячейки. */
    private void addRuledTable(Table table, List<TableBlock> result) {
        if (table.getRowCount() < 2 || table.getColCount() < 2) return;
        List<List<String>> rows = table.getRows().stream()
                .map(row -> row.stream().map(cell -> cell.getText()).toList()).toList();
        if (rows.stream().flatMap(List::stream).allMatch(String::isBlank)) return;
        boolean review = rows.stream().anyMatch(row -> row.size() != table.getColCount() || row.stream().anyMatch(String::isBlank));
        Box box = new Box(table.getLeft(), table.getTop(), table.getRight(), table.getBottom());
        result.add(new TableBlock(box, TableRenderer.render(rows), review));
    }
}
