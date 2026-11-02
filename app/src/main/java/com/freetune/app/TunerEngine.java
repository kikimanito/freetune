package com.freetune.app;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import android.os.Build;
import android.os.Process;
import android.util.Log;

/**
 * Captures microphone audio on a background thread, meters its level and runs
 * pitch detection roughly every 46 ms.
 */
public final class TunerEngine {

    private static final String TAG = "TunerEngine";

    private static final int INPUT_SAMPLE_RATE = 44100;
    private static final int DECIMATION = 2;
    private static final int ANALYSIS_SAMPLE_RATE = INPUT_SAMPLE_RATE / DECIMATION;

    /** ~186 ms of audio at 44.1 kHz. */
    private static final int FRAME_SIZE = 8192;
    /** ~46 ms: how often a new result is produced. */
    private static final int HOP_SIZE = 2048;
    private static final int DECIMATED_SIZE = FRAME_SIZE / DECIMATION;

    private static final float MIN_LEVEL_DBFS = -62f;
    private static final float MIN_DBFS = -100f;
    private static final float MIN_FREQUENCY = 25f;
    private static final float MAX_FREQUENCY = 1600f;

    public interface Listener {
        void onReading(float dbfs, float frequencyHz, boolean hasPitch);

        void onError(String message);
    }

    private final Object lock = new Object();
    private final Context context;

    private volatile boolean running;
    private volatile Listener listener;
    private volatile int sessionId;
    private Thread thread;
    private AudioRecord audioRecord;

    private final PitchDetector pitchDetector =
            new PitchDetector(ANALYSIS_SAMPLE_RATE, MIN_FREQUENCY, MAX_FREQUENCY);
    private final float[] lowPass = designLowPass(31, INPUT_SAMPLE_RATE, 5000f);
    private final float[] frame = new float[FRAME_SIZE];
    private final float[] decimated = new float[DECIMATED_SIZE];
    private final short[] readBuffer = new short[HOP_SIZE];
    private int frameFilled;

    public TunerEngine(Context context) {
        this.context = context.getApplicationContext();
    }

    public boolean isRunning() {
        return running;
    }

    public void start(Listener listener) {
        synchronized (lock) {
            if (listener == null) {
                return;
            }
            this.listener = listener;
            if (running) {
                return;
            }
            running = true;
            frameFilled = 0;
            final int session = ++sessionId;
            thread = new Thread(() -> captureLoop(session), "FreeTune-Audio");
            thread.setDaemon(true);
            thread.start();
        }
    }

    public void stop() {
        Thread worker;
        AudioRecord record;
        synchronized (lock) {
            running = false;
            sessionId++;
            listener = null;
            worker = thread;
            record = audioRecord;
            thread = null;
            audioRecord = null;
        }

        if (record != null) {
            try {
                record.stop();
            } catch (Exception ignored) {
                // The capture thread may already have stopped it.
            }
        }

        if (worker != null && worker != Thread.currentThread()) {
            try {
                worker.join(600);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
    }

    private void captureLoop(int session) {
        Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO);
        AudioRecord record = null;
        try {
            record = createAudioRecord();
            if (record == null) {
                notifyError(session, "Could not open the microphone.");
                return;
            }

            synchronized (lock) {
                if (!running || sessionId != session) {
                    record.release();
                    return;
                }
                audioRecord = record;
            }

            record.startRecording();
            if (record.getRecordingState() != AudioRecord.RECORDSTATE_RECORDING) {
                notifyError(session, "The microphone could not start recording.");
                return;
            }

            while (running && sessionId == session) {
                int read = record.read(readBuffer, 0, readBuffer.length);
                if (read > 0) {
                    appendSamples(read);
                } else if (read == AudioRecord.ERROR_INVALID_OPERATION
                        || read == AudioRecord.ERROR_BAD_VALUE) {
                    notifyError(session, "Microphone read failed.");
                    break;
                }
            }
        } catch (SecurityException e) {
            notifyError(session, "Microphone permission is required.");
        } catch (Throwable t) {
            Log.e(TAG, "Audio capture failed", t);
            notifyError(session, "Microphone error: " + t.getMessage());
        } finally {
            synchronized (lock) {
                if (audioRecord == record) {
                    audioRecord = null;
                }
                if (sessionId == session) {
                    running = false;
                }
            }
            if (record != null) {
                try {
                    record.stop();
                } catch (Exception ignored) {
                }
                record.release();
            }
        }
    }

    private void appendSamples(int count) {
        int offset = 0;
        while (offset < count) {
            int room = FRAME_SIZE - frameFilled;
            int copy = Math.min(room, count - offset);
            for (int i = 0; i < copy; i++) {
                frame[frameFilled + i] = readBuffer[offset + i] / 32768f;
            }
            frameFilled += copy;
            offset += copy;

            if (frameFilled == FRAME_SIZE) {
                processFrame();
                System.arraycopy(frame, HOP_SIZE, frame, 0, FRAME_SIZE - HOP_SIZE);
                frameFilled = FRAME_SIZE - HOP_SIZE;
            }
        }
    }

    private void processFrame() {
        double sumOfSquares = 0.0;
        for (int i = 0; i < FRAME_SIZE; i++) {
            double sample = frame[i];
            sumOfSquares += sample * sample;
        }
        double rms = Math.sqrt(sumOfSquares / FRAME_SIZE);
        float dbfs = (float) (20.0 * Math.log10(Math.max(rms, 1e-7)));
        if (dbfs < MIN_DBFS) {
            dbfs = MIN_DBFS;
        } else if (dbfs > 0f) {
            dbfs = 0f;
        }

        float frequency = 0f;
        boolean hasPitch = false;

        if (dbfs >= MIN_LEVEL_DBFS) {
            decimate();
            PitchDetector.Result result = pitchDetector.detect(decimated, decimated.length);
            if (result != null) {
                frequency = result.frequencyHz;
                hasPitch = true;
            }
        }

        Listener current = listener;
        if (current != null) {
            current.onReading(dbfs, frequency, hasPitch);
        }
    }

    private void decimate() {
        final int taps = lowPass.length;
        final int half = taps / 2;
        for (int j = 0; j < DECIMATED_SIZE; j++) {
            int center = j * DECIMATION;
            float sum = 0f;
            for (int k = 0; k < taps; k++) {
                int index = center + k - half;
                if (index >= 0 && index < FRAME_SIZE) {
                    sum += frame[index] * lowPass[k];
                }
            }
            decimated[j] = sum;
        }
    }

    private AudioRecord createAudioRecord() {
        if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) {
            Log.w(TAG, "RECORD_AUDIO permission is not granted");
            return null;
        }

        int minBuffer = AudioRecord.getMinBufferSize(
                INPUT_SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT);
        if (minBuffer <= 0) {
            Log.e(TAG, "Unsupported AudioRecord configuration, minBuffer=" + minBuffer);
            return null;
        }

        // A little more than minimum keeps reads from starving without adding
        // noticeable latency.
        int bufferBytes = Math.max(minBuffer * 2, HOP_SIZE * 2 * 4);

        int[] sources;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            sources = new int[]{
                    MediaRecorder.AudioSource.UNPROCESSED,
                    MediaRecorder.AudioSource.VOICE_RECOGNITION,
                    MediaRecorder.AudioSource.MIC
            };
        } else {
            sources = new int[]{
                    MediaRecorder.AudioSource.VOICE_RECOGNITION,
                    MediaRecorder.AudioSource.MIC
            };
        }

        for (int source : sources) {
            try {
                AudioRecord record = new AudioRecord(
                        source,
                        INPUT_SAMPLE_RATE,
                        AudioFormat.CHANNEL_IN_MONO,
                        AudioFormat.ENCODING_PCM_16BIT,
                        bufferBytes);
                if (record.getState() == AudioRecord.STATE_INITIALIZED) {
                    return record;
                }
                record.release();
            } catch (Exception e) {
                Log.w(TAG, "Audio source " + source + " unavailable", e);
            }
        }
        return null;
    }

    private void notifyError(int session, String message) {
        Listener current = listener;
        if (current != null && sessionId == session) {
            current.onError(message);
        }
    }

    /**
     * 31-tap Hamming-windowed sinc low-pass. Applied before decimating 44.1 kHz
     * to 22.05 kHz so high harmonics do not alias into the pitch range.
     */
    private static float[] designLowPass(int taps, float sampleRate, float cutoffHz) {
        float[] coefficients = new float[taps];
        int middle = (taps - 1) / 2;
        double normalizedCutoff = cutoffHz / (double) sampleRate;
        double sum = 0.0;

        for (int i = 0; i < taps; i++) {
            int offset = i - middle;
            double sinc = offset == 0
                    ? 2.0 * normalizedCutoff
                    : Math.sin(2.0 * Math.PI * normalizedCutoff * offset)
                    / (Math.PI * offset);
            double hamming = 0.54 - 0.46 * Math.cos(2.0 * Math.PI * i / (taps - 1));
            double value = sinc * hamming;
            coefficients[i] = (float) value;
            sum += value;
        }

        if (Math.abs(sum) > 1e-9) {
            for (int i = 0; i < taps; i++) {
                coefficients[i] = (float) (coefficients[i] / sum);
            }
        }
        return coefficients;
    }
}
