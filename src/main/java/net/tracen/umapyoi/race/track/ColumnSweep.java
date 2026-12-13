package net.tracen.umapyoi.race.track;

import java.util.function.IntConsumer;

/**
 * Goes over a box of columns (min X, max X, min Z, max Z, the maxima exclusive) a slice at a time, X outer and Z inner,
 * telling who asked every tenth of the way: what each of the builders does in its ground pass.
 */
final class ColumnSweep {
    /** How often, in columns, the time is looked at. */
    private static final int TIME_CHECK_EVERY = 64;

    interface Column {
        void at(int i, int k);
    }

    private final int minX, maxX, minZ, maxZ;
    private final IntConsumer onProgress;
    private int i, k, lastTenth;

    ColumnSweep(int[] box, IntConsumer onProgress) {
        this.minX = box[0];
        this.maxX = box[1];
        this.minZ = box[2];
        this.maxZ = box[3];
        this.onProgress = onProgress;
        this.i = minX;
        this.k = minZ;
    }

    /**
     * Does up to {@code budget} more columns, stopping early once {@code until} (System.nanoTime) has passed.
     *
     * @param until when this tick's time is up; Long.MAX_VALUE for never
     * @return true once every column has been done
     */
    boolean step(int budget, long until, Column column) {
        for (int done = 0; done < budget && i < maxX && (done % TIME_CHECK_EVERY != 0 || System.nanoTime() < until); done++) {
            column.at(i, k);
            if (++k >= maxZ) {
                k = minZ;
                i++;
            }
        }
        int tenth = 10 * (i - minX) / Math.max(1, maxX - minX);
        if (tenth != lastTenth) {
            lastTenth = tenth;
            onProgress.accept(tenth * 10);
        }
        return i >= maxX;
    }
}
