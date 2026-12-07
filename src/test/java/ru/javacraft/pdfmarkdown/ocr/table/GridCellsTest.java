package ru.javacraft.pdfmarkdown.ocr.table;

import org.junit.jupiter.api.Test;
import java.util.List;
import static org.assertj.core.api.Assertions.assertThat;

/** Отличает узкую служебную строку номеров колонок от обычных числовых данных. */
class GridCellsTest {
    /** Не удаляет числовую строку таблицы только из-за последовательности 1..N. */
    @Test void preservesNumericDataWithNormalRowHeight() {
        var header = List.of("A", "B", "C", "D", "E", "F");
        var numbers = List.of("1", "2", "3", "4", "5", "6");
        var rows = List.of(header, numbers, numbers);
        assertThat(GridCells.withoutNumbering(rows, List.of(0, 40, 80, 120))).isEqualTo(rows);
        assertThat(GridCells.withoutNumbering(rows, List.of(0, 10, 20, 80))).isEqualTo(rows);
    }

    /** Удаляет только короткую строку номеров между высокой шапкой и высокой строкой данных. */
    @Test void removesThinColumnNumbersBelowMultilineHeader() {
        var header = List.of("A", "B", "C", "D", "E", "F");
        var numbers = List.of("1", "2", "3", "4", "5", "6");
        var data = List.of("1", "Текст", "3", "4", "5", "6");
        assertThat(GridCells.withoutNumbering(List.of(header, numbers, data), List.of(0, 100, 110, 200)))
                .containsExactly(header, data);
    }
}
