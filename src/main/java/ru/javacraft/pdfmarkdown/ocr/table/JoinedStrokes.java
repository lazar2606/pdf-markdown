package ru.javacraft.pdfmarkdown.ocr.table;

import ru.javacraft.pdfmarkdown.ocr.table.GridStrokes.Stroke;
import java.util.ArrayList;
import java.util.List;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.Map;

/** Соединяет пересекающиеся пиксельные полосы слегка наклонённой или искривлённой рамки. */
final class JoinedStrokes {
    /** Запрещает создание экземпляров объединителя. */
    private JoinedStrokes() { }

    /** Не требует, чтобы линия скана целиком лежала в одной строке пикселей. */
    static List<Stroke> join(List<Stroke> source) {
        return components(source).stream().map(JoinedStrokes::summary).toList();
    }

    /** Возвращает исходные штрихи каждой рамки для точного удаления линий перед OCR. */
    static List<List<Stroke>> components(List<Stroke> source) {
        List<Stroke> sorted = source.stream().sorted(Comparator.comparingInt(Stroke::position)).toList();
        int[] parents = new int[sorted.size()];
        for (int index = 0; index < parents.length; index++) parents[index] = index;
        for (int index = 0; index < sorted.size(); index++) {
            Stroke current = sorted.get(index);
            for (int other = index + 1; other < sorted.size(); other++) {
                Stroke next = sorted.get(other);
                if (next.position() - current.position() > 3) break;
                if (Math.min(current.end(), next.end()) - Math.max(current.start(), next.start()) >= 8)
                    parents[root(parents, other)] = root(parents, index);
            }
        }
        Map<Integer, List<Stroke>> groups = new LinkedHashMap<>();
        for (int index = 0; index < parents.length; index++)
            groups.computeIfAbsent(root(parents, index), key -> new ArrayList<>()).add(sorted.get(index));
        return List.copyOf(groups.values());
    }

    /** Укорачивает пути поиска связных пиксельных полос. */
    private static int root(int[] parents, int index) {
        while (parents[index] != index) { parents[index] = parents[parents[index]]; index = parents[index]; }
        return index;
    }

    /** Сохраняет среднее положение длинной линии и полную протяжённость её фрагментов. */
    static Stroke summary(List<Stroke> source) {
        int start = Integer.MAX_VALUE, end = 0;
        long weight = 0, position = 0;
        for (Stroke line : source) {
            int length = line.end() - line.start();
            start = Math.min(start, line.start()); end = Math.max(end, line.end());
            weight += length; position += (long) line.position() * length;
        }
        return new Stroke((int) (position / weight), start, end, 1);
    }
}
