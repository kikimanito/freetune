package com.freetune.app;

import java.util.Random;

/**
 * Standalone accuracy check for {@link PitchDetector} and {@link Tuning}.
 * Run without Android or JUnit:
 *
 *   javac -d /tmp/freetune-check \
 *       app/src/main/java/com/freetune/app/PitchDetector.java \
 *       app/src/main/java/com/freetune/app/Tuning.java \
 *       tools/PitchDetectorCheck.java
 *   java -cp /tmp/freetune-check com.freetune.app.PitchDetectorCheck
 */
public final class PitchDetectorCheck {

    private static final int SAMPLE_RATE = 22050;
    private static final int FRAME_SIZE = 4096;

    private static int failures;

    public static void main(String[] args) {
        PitchDetector detector = new PitchDetector(SAMPLE_RATE, 25f, 1600f);

        double[] frequencies = {
                25.00, 30.87, 36.71, 41.20, 55.00, 61.74, 82.41, 98.00,
                110.00, 146.83, 196.00, 246.94, 329.63, 440.00, 659.26,
                987.77, 1318.51
        };

        System.out.printf("Pitch detector accuracy (%d Hz, %d-sample frame)%n",
                SAMPLE_RATE, FRAME_SIZE);
        System.out.println(" target Hz | detected Hz | error cents | confidence");
        System.out.println("-----------+-------------+-------------+-----------");

        Random random = new Random(7);
        for (double frequency : frequencies) {
            float[] samples = pluckedString(frequency, 0.55f, random);
            PitchDetector.Result result = detector.detect(samples, samples.length);
            if (result == null) {
                System.out.printf("%10.2f | %11s | %11s | %s%n",
                        frequency, "none", "n/a", "FAILED");
                failures++;
                continue;
            }

            double errorCents = 1200.0
                    * Math.log(result.frequencyHz / frequency)
                    / Math.log(2.0);

            System.out.printf("%10.2f | %11.2f | %+11.2f | %.3f%n",
                    frequency, result.frequencyHz, errorCents, result.confidence);

            if (Math.abs(errorCents) > 3.0) {
                failures++;
            }
        }

        System.out.println();
        checkEqual("noteName(40)", "E2", Tuning.noteName(40));
        checkEqual("noteName(23)", "B0", Tuning.noteName(23));
        checkEqual("noteName(69)", "A4", Tuning.noteName(69));
        checkEqual("noteName(88)", "E6", Tuning.noteName(88));
        checkEqual("midiForFrequency(82.41)", 40, Tuning.midiForFrequency(82.41));

        double a4Sharp = Tuning.A4_HZ * Math.pow(2.0, 7.0 / 1200.0);
        int midi = Tuning.midiForFrequency(a4Sharp);
        double cents = Tuning.centsForFrequency(a4Sharp, midi);
        checkEqual("A4 + 7 cents MIDI", 69, midi);
        if (Math.abs(cents - 7.0) > 0.01) {
            System.out.printf("FAIL: A4 + 7 cents measured as %+.2f%n", cents);
            failures++;
        } else {
            System.out.printf("PASS: A4 + 7 cents measured as %+.2f%n", cents);
        }

        if (failures > 0) {
            System.out.println();
            System.out.println(failures + " check(s) failed");
            System.exit(1);
        }
        System.out.println();
        System.out.println("All checks passed.");
    }

    private static float[] pluckedString(double frequency, float amplitude, Random random) {
        float[] samples = new float[FRAME_SIZE];
        double phase = random.nextDouble() * Math.PI * 2.0;
        double[] harmonicGains = {1.0, 0.40, 0.18, 0.09};

        for (int i = 0; i < samples.length; i++) {
            double t = i / (double) SAMPLE_RATE;
            double value = 0.0;
            for (int h = 0; h < harmonicGains.length; h++) {
                value += harmonicGains[h]
                        * Math.sin(2.0 * Math.PI * frequency * (h + 1) * t + phase * (h + 1));
            }
            value += (random.nextDouble() - 0.5) * 0.004;
            samples[i] = (float) (value * amplitude);
        }
        return samples;
    }

    private static void checkEqual(String label, Object expected, Object actual) {
        boolean passed = expected.equals(actual);
        if (!passed) {
            failures++;
        }
        System.out.printf("%s: %s (expected %s, got %s)%n",
                passed ? "PASS" : "FAIL", label, expected, actual);
    }
}
