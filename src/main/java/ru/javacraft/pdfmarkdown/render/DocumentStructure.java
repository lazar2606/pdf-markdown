package ru.javacraft.pdfmarkdown.render;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.interactive.documentnavigation.outline.PDDocumentOutline;
import org.apache.pdfbox.pdmodel.interactive.documentnavigation.outline.PDOutlineItem;

import java.util.*;
import java.util.regex.Pattern;

import static ru.javacraft.pdfmarkdown.model.Layout.*;

public final class DocumentStructure {
    private static final Pattern LIST = Pattern.compile("^(?:[•●▪◦‣*+-]\\s+|\\d{1,4}[.)]\\s+).+");
    private final Map<Integer, Long> fontWeights = new HashMap<>();
    private final Map<String, Set<Integer>> marginPages = new HashMap<>();
    private final Map<String, Integer> outlineLevels = new HashMap<>();
    private final int pages;
    private List<Integer> headingSizes = List.of();
    private float bodySize = 10;

    /** Загружает закладки и число страниц для анализа структуры. */
    public DocumentStructure(PDDocument document) {
        pages = document.getNumberOfPages();
        PDDocumentOutline outline = document.getDocumentCatalog().getDocumentOutline();
        if (outline != null) collectOutline(outline.getFirstChild(), 1, new HashSet<>());
    }

    /** Обходит закладки с защитой от циклов и чрезмерной глубины. */
    private void collectOutline(PDOutlineItem item, int level, Set<Object> seen) {
        while (item != null && seen.size() < 10000 && seen.add(item.getCOSObject())) {
            if (item.getTitle() != null) outlineLevels.put(normalize(item.getTitle()), Math.min(level, 6));
            if (level < 6) collectOutline(item.getFirstChild(), level + 1, seen);
            item = item.getNextSibling();
        }
    }

    /** Накапливает частоты шрифтов и повторений колонтитулов одной страницы. */
    public void observe(List<Line> lines, int page, float height) {
        for (Line l : lines) {
            fontWeights.merge(Math.round(l.size()), (long) l.text().length(), Long::sum);
            if (margin(l, height)) marginPages.computeIfAbsent(marginKey(l, height), k -> new HashSet<>()).add(page);
        }
    }

    /** Определяет основной шрифт документа и уровни крупных заголовков. */
    public void finish() {
        bodySize = fontWeights.entrySet().stream().max(Map.Entry.comparingByValue()).map(Map.Entry::getKey).orElse(10);
        headingSizes = fontWeights.keySet().stream().filter(s -> s > bodySize * 1.15).sorted(Comparator.reverseOrder()).toList();
    }

    /** Отличает повторяющийся колонтитул от уникального заголовка. */
    public boolean isRepeatedMargin(Line l, float height) {
        boolean pageNumber = l.text().matches("(?iu)^(?:(?:page|страница|стр\\.)\\s*)?\\d+(?:\\s*(?:of|из|/)\\s*\\d+)?$");
        if (headingLevel(l) > 0 && !pageNumber) return false;
        return pages >= 3 && margin(l, height)
                && marginPages.getOrDefault(marginKey(l, height), Set.of()).size() >= Math.max(3, Math.ceil(pages * .6));
    }

    /** Проверяет расположение строки в крайней верхней или нижней полосе. */
    private static boolean margin(Line l, float height) {
        return l.box().bottom() < height * .075 || l.box().top() > height * .925;
    }

    /** Нормализует колонтитул для сопоставления страниц с разными номерами. */
    private static String marginKey(Line line, float height) {
        return (line.box().top() < height / 2 ? "top:" : "bottom:") + normalize(line.text()).replaceAll("\\d+", "#");
    }

    /** Нормализует пробелы и регистр при сопоставлении заголовков. */
    static String normalize(String value) { return value.strip().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT); }

    /** Определяет уровень заголовка по закладкам, размеру и начертанию. */
    int headingLevel(Line line) {
        if (line.text().length() > 160) return 0;
        Integer outline = outlineLevels.get(normalize(line.text()));
        if (outline != null) return outline;
        int index = headingSizes.indexOf(Math.round(line.size()));
        if (index >= 0) return Math.min(6, index + 1);
        if (isList(line)) return 0;
        return line.bold() && line.text().length() < 100 ? Math.min(6, headingSizes.size() + 1) : 0;
    }

    /** Проверяет маркер ненумерованного или нумерованного списка. */
    static boolean isList(Line l) { return isListText(l.text()); }

    /** Проверяет маркер списка в уже отформатированном тексте абзаца. */
    static boolean isListText(String text) { return LIST.matcher(text).matches(); }
}
