package com.mcdev.signalworks;

/** CEE supplies a signed sample at 1 microtick, otherwise the RMS within that one tick. */
final class VoltageWindow {
    private static final int WINDOW = 32;
    private static final double[][] WEIGHTS = new double[WINDOW+1][];
    static {
        // Blackman window suppresses the phase-dependent ripple of a partial electrical cycle.
        for (int n=8; n<=WINDOW; n++) {
            double[] w = WEIGHTS[n] = new double[n];
            for (int i=0; i<n; i++) {
                double angle = 2 * Math.PI * (i + .5) / n;
                w[i] = (.42 - .5 * Math.cos(angle) + .08 * Math.cos(2 * angle)) / (.42 * n);
            }
        }
    }
    private double[] squares;
    private double last;
    private int index, size, steady, absent;
    private boolean dc;

    double update(double sample) {
        if (!Double.isFinite(sample)) sample = 0;
        if (Math.abs(sample) < .001) {
            if (++absent > 1 || size == 0) { clear(); dc = false; last = 0; return 0; }
        } else absent = 0;
        boolean flat = Math.abs(sample - last) < Math.max(.03, Math.abs(sample) * .0005);
        // A DC circuit sags when a heater connects. Keep tracking the actual voltage under load.
        if (size == 0 && (flat || last == 0 || dc && Math.abs(sample-last) < Math.abs(last)*.10)) {
            boolean first = last == 0;
            dc = !first;
            last = sample;
            return first ? 0 : Math.abs(sample);
        }
        dc = false;
        if (squares == null) squares = new double[WINDOW];
        if (size == 0) append(last);
        last = sample;
        steady = flat ? steady + 1 : 0;
        if (steady >= 2) { clear(); dc = true; return Math.abs(sample); }
        append(sample);
        if (size < 8) return 0;
        double mean = 0;
        var weights = WEIGHTS[size];
        for (int i=0; i<size; i++) mean += squares[(index-1-i) & (WINDOW-1)] * weights[i];
        return Math.sqrt(mean);
    }

    private void append(double sample) {
        if (size < WINDOW) size++;
        squares[index] = sample * sample;
        index = (index + 1) & (WINDOW - 1);
    }

    private void clear() {
        index = size = steady = 0;
    }
}
