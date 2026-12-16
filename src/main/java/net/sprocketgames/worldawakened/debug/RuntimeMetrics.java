package net.sprocketgames.worldawakened.debug;

import java.util.Locale;
import java.util.concurrent.atomic.LongAccumulator;
import java.util.concurrent.atomic.LongAdder;

/** Constant-space measurements. No player IDs or event history retained. */
public enum RuntimeMetrics {
    SPAWN, ATTRIBUTION, RULES, LOOT, SCHEDULER, PARTICLES;

    public static final LongAdder evaluations = new LongAdder();
    public static final LongAdder matched = new LongAdder();
    public static final LongAdder cappedRules = new LongAdder();
    public static final LongAdder cappedActions = new LongAdder();
    public static final LongAdder mutations = new LongAdder();
    public static final LongAdder components = new LongAdder();
    public static final LongAdder cappedMutators = new LongAdder();
    public static final LongAdder cappedComponents = new LongAdder();

    private final LongAdder calls = new LongAdder();
    private final LongAdder nanos = new LongAdder();
    private final LongAccumulator peak = new LongAccumulator(Math::max, 0);

    public void record(long start) {
        long elapsed = System.nanoTime() - start;
        calls.increment();
        nanos.add(elapsed);
        peak.accumulate(elapsed);
    }

    public String summary() {
        long count = calls.sum();
        return String.format(Locale.ROOT, "%d calls, avg %.2f us, peak %.2f us, total %.2f ms",
                count, nanos.sum() / (1000.0 * Math.max(1L, count)), peak.get() / 1000.0, nanos.sum() / 1_000_000.0);
    }

    public static void reset() {
        evaluations.reset();
        matched.reset();
        cappedRules.reset();
        cappedActions.reset();
        mutations.reset();
        components.reset();
        cappedMutators.reset();
        cappedComponents.reset();
        for (RuntimeMetrics metric : values()) {
            metric.calls.reset();
            metric.nanos.reset();
            metric.peak.reset();
        }
    }
}
