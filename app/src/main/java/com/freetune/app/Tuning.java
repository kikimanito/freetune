package com.freetune.app;

/**
 * Small helpers for turning a frequency into a chromatic note and a cents offset.
 */
public final class Tuning {

    public static final double A4_HZ = 440.0;

    private static final String[] NOTE_NAMES = {
            "C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B"
    };

    private static final double LOG2 = Math.log(2.0);

    private Tuning() {
    }

    /** Nearest MIDI note for a frequency, using A4 = 440 Hz. */
    public static int midiForFrequency(double frequencyHz) {
        return (int) Math.round(69.0 + 12.0 * Math.log(frequencyHz / A4_HZ) / LOG2);
    }

    /** Exact frequency of a MIDI note. */
    public static double frequencyForMidi(int midiNote) {
        return A4_HZ * Math.pow(2.0, (midiNote - 69) / 12.0);
    }

    /** Difference between a frequency and a target note, in cents. */
    public static double centsForFrequency(double frequencyHz, int midiNote) {
        return 1200.0 * Math.log(frequencyHz / frequencyForMidi(midiNote)) / LOG2;
    }

    /** Note name with octave, for example "E2" or "A#3". */
    public static String noteName(int midiNote) {
        int index = ((midiNote % 12) + 12) % 12;
        int octave = (int) Math.floor(midiNote / 12.0) - 1;
        return NOTE_NAMES[index] + octave;
    }
}
