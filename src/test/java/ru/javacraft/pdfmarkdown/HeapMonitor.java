package ru.javacraft.pdfmarkdown;

import java.lang.management.ManagementFactory;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

/** Измеряет Java heap внутри дочерней JVM; нативная память OCR в эти значения не входит. */
final class HeapMonitor implements AutoCloseable {
    private final AtomicLong peak = new AtomicLong();
    private final long started = System.nanoTime();
    private final ScheduledExecutorService sampler = Executors.newSingleThreadScheduledExecutor();

    /** Измеряет занятую кучу каждые 50 мс на протяжении всей конвертации. */
    HeapMonitor() { sampler.scheduleAtFixedRate(this::sample, 0, 50, TimeUnit.MILLISECONDS); }

    /** Фиксирует пик занятой Java-памяти без принудительного запуска GC. */
    private void sample() {
        peak.accumulateAndGet(ManagementFactory.getMemoryMXBean().getHeapMemoryUsage().getUsed(), Math::max);
    }

    /** Возвращает наблюдаемые показатели отдельно от ограничения Xmx. */
    Map<String, Object> metrics() {
        sample();
        long collections = ManagementFactory.getGarbageCollectorMXBeans().stream().mapToLong(bean -> Math.max(0, bean.getCollectionCount())).sum();
        return Map.of("maxHeapBytes", Runtime.getRuntime().maxMemory(), "sampledPeakHeapBytes", peak.get(),
                "elapsedMillis", TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started), "gcCollections", collections,
                "javaVersion", System.getProperty("java.version"));
    }

    /** Завершает поток измерения после успеха или ошибки конвертации. */
    @Override public void close() { sampler.shutdownNow(); }
}
