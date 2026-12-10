package dev.oriel.engine.diag;

/** Opt-in timings for comparing real page opens in a development client. */
public final class PageOpenTiming {
    private static final boolean ENABLED = Boolean.getBoolean("oriel.pageOpenTiming");

    private PageOpenTiming() {}

    public static long start() {
        return ENABLED ? System.nanoTime() : 0;
    }

    public static void end(long start, String stage, String source) {
        if (start != 0) {
            System.out.println("ORIEL_OPEN stage=" + stage + " elapsedNs=" + (System.nanoTime() - start) + " source=" + source);
        }
    }
}
