package ru.javacraft.pdfmarkdown.render;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import static ru.javacraft.pdfmarkdown.model.Layout.*;

final class ReadingOrder {
    /** Запрещает создание экземпляров алгоритма порядка чтения. */
    private ReadingOrder() { }

    /** Рекурсивно разделяет страницу по промежуткам между блоками и колонками. */
    static List<Block> order(List<Block> source) {
        if (source.size() < 2) return source;
        List<Block> byY = sorted(source, false);
        float horizontal = splitPosition(byY, false);
        if (horizontal >= 0) return partition(source, horizontal, false);
        float vertical = splitPosition(sorted(source, true), true);
        return vertical >= 0 ? partition(source, vertical, true) : byY;
    }

    /** Сортирует блоки вдоль выбранной оси, сохраняя порядок слева направо. */
    private static List<Block> sorted(List<Block> blocks, boolean vertical) {
        Comparator<Block> comparator = vertical
                ? Comparator.comparingDouble(b -> b.box().left())
                : Comparator.comparingDouble((Block b) -> b.box().top()).thenComparingDouble(b -> b.box().left());
        return blocks.stream().sorted(comparator).toList();
    }

    /** Находит самый широкий непрерывный промежуток, достаточный для разделения. */
    private static float splitPosition(List<Block> blocks, boolean vertical) {
        float edge = end(blocks.get(0), vertical);
        float bestGap = vertical ? 18 : 12;
        float split = -1;
        for (int i = 1; i < blocks.size(); i++) {
            Block block = blocks.get(i);
            float start = vertical ? block.box().left() : block.box().top();
            if (start - edge > bestGap) {
                bestGap = start - edge;
                split = (edge + start) / 2;
            }
            edge = Math.max(edge, end(block, vertical));
        }
        return split;
    }

    /** Возвращает дальний край блока вдоль выбранной оси. */
    private static float end(Block block, boolean vertical) {
        return vertical ? block.box().right() : block.box().bottom();
    }

    /** Обходит первую область целиком перед переходом ко второй. */
    private static List<Block> partition(List<Block> blocks, float split, boolean vertical) {
        List<Block> first = new ArrayList<>();
        List<Block> second = new ArrayList<>();
        for (Block block : blocks) {
            ((vertical ? block.box().left() : block.box().top()) < split ? first : second).add(block);
        }
        List<Block> result = new ArrayList<>(order(first));
        result.addAll(order(second));
        return result;
    }
}
