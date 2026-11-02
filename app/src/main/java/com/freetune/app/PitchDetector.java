package com.freetune.app;

/**
 * Monophonic pitch detector based on the YIN algorithm.
 *
 * <p>The detector expects mono samples at a fixed sample rate. It works well for
 * guitar and bass because YIN is tolerant of the strong harmonics produced by
 * plucked strings.</p>
 */
public final class PitchDetector {

    public static final class Result {
        public final float frequencyHz;
        public final float confidence;

        Result(float frequencyHz, float confidence) {
            this.frequencyHz = frequencyHz;
            this.confidence = confidence;
        }
    }

    private static final float YIN_THRESHOLD = 0.15f;
    private static final float MIN_CONFIDENCE = 0.60f;
    private static final float MAX_FALLBACK_VALUE = 0.35f;

    private final int sampleRate;
    private final float minFrequency;
    private final float maxFrequency;
    private final int minTau;
    private final int maxTau;

    /** Difference function, later replaced in place by the cumulative mean normalized version. */
    private final float[] cmndf;

    public PitchDetector(int sampleRate, float minFrequency, float maxFrequency) {
        if (sampleRate <= 0) {
            throw new IllegalArgumentException("sampleRate must be positive");
        }
        if (minFrequency <= 0f || maxFrequency <= minFrequency) {
            throw new IllegalArgumentException("invalid frequency range");
        }
        this.sampleRate = sampleRate;
        this.minFrequency = minFrequency;
        this.maxFrequency = maxFrequency;
        this.maxTau = (int) Math.floor(sampleRate / minFrequency);
        this.minTau = Math.max(2, (int) Math.floor(sampleRate / maxFrequency));
        this.cmndf = new float[maxTau + 1];
    }

    /**
     * @param samples  mono samples in the range -1..1
     * @param length   number of valid samples
     * @return the detected pitch, or {@code null} when the signal is not periodic enough
     */
    public Result detect(float[] samples, int length) {
        if (samples == null || length < maxTau * 2 || length > samples.length) {
            return null;
        }

        final int integrationWindow = length - maxTau;

        // YIN difference function: d(tau) = sum (x[i] - x[i + tau])^2
        for (int tau = 1; tau <= maxTau; tau++) {
            float sum = 0f;
            for (int i = 0; i < integrationWindow; i++) {
                float delta = samples[i] - samples[i + tau];
                sum += delta * delta;
            }
            cmndf[tau] = sum;
        }

        // Cumulative mean normalized difference. This also makes the result
        // independent of the overall signal level.
        cmndf[0] = 1f;
        float runningSum = 0f;
        for (int tau = 1; tau <= maxTau; tau++) {
            runningSum += cmndf[tau];
            if (runningSum > 0f) {
                cmndf[tau] = cmndf[tau] * tau / runningSum;
            } else {
                cmndf[tau] = 1f;
            }
        }

        int bestTau = -1;

        // The first dip below the threshold is the fundamental period.
        for (int tau = minTau; tau <= maxTau; tau++) {
            if (cmndf[tau] < YIN_THRESHOLD) {
                while (tau + 1 <= maxTau && cmndf[tau + 1] < cmndf[tau]) {
                    tau++;
                }
                bestTau = tau;
                break;
            }
        }

        if (bestTau < 0) {
            // No strong dip: fall back to the global minimum, but reject noise.
            float bestValue = Float.MAX_VALUE;
            for (int tau = minTau; tau <= maxTau; tau++) {
                if (cmndf[tau] < bestValue) {
                    bestValue = cmndf[tau];
                    bestTau = tau;
                }
            }
            if (bestTau < 0 || bestValue > MAX_FALLBACK_VALUE) {
                return null;
            }
        }

        float confidence = 1f - cmndf[bestTau];
        if (confidence < MIN_CONFIDENCE) {
            return null;
        }

        // Parabolic interpolation around the integer lag gives sub-sample accuracy.
        float refinedTau = bestTau;
        if (bestTau > 1 && bestTau < maxTau) {
            float before = cmndf[bestTau - 1];
            float at = cmndf[bestTau];
            float after = cmndf[bestTau + 1];
            float denominator = 2f * (before - 2f * at + after);
            if (Math.abs(denominator) > 1e-9f) {
                float offset = (before - after) / denominator;
                if (offset > -0.5f && offset < 0.5f) {
                    refinedTau = bestTau + offset;
                }
            }
        }

        if (refinedTau <= 0f) {
            return null;
        }

        float frequency = sampleRate / refinedTau;
        if (Float.isNaN(frequency) || Float.isInfinite(frequency)
                || frequency < minFrequency || frequency > maxFrequency) {
            return null;
        }
        return new Result(frequency, confidence);
    }
}
