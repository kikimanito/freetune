package com.freetune.app;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import java.util.Locale;

public final class MainActivity extends Activity implements TunerEngine.Listener {

    private static final int REQUEST_MICROPHONE = 1001;
    private static final String PREFS_NAME = "freetune";
    private static final String PREF_INSTRUMENT = "instrument";
    private static final String PREF_MIC_REQUESTED = "mic_requested";
    private static final float IN_TUNE_CENTS = 5f;

    private enum Instrument {
        GUITAR(60f, 1500f, R.string.hint_guitar),
        BASS(25f, 600f, R.string.hint_bass);

        final float minFrequency;
        final float maxFrequency;
        final int hintRes;

        Instrument(float minFrequency, float maxFrequency, int hintRes) {
            this.minFrequency = minFrequency;
            this.maxFrequency = maxFrequency;
            this.hintRes = hintRes;
        }
    }

    private SharedPreferences preferences;
    private TunerEngine engine;

    private TextView statusView;
    private TextView frequencyView;
    private TextView centsView;
    private TextView levelView;
    private TextView hintView;
    private TextView versionView;
    private TextView guitarButton;
    private TextView bassButton;
    private TextView permissionTitle;
    private TextView permissionMessage;
    private Button permissionButton;
    private View permissionOverlay;
    private TunerGaugeView gauge;
    private LevelMeterView meter;

    private Instrument instrument = Instrument.GUITAR;
    private boolean resumed;
    private boolean errorMode;
    private boolean showingPitch;

    private float smoothedDb = -100f;
    private float smoothedFrequency;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        setContentView(R.layout.activity_main);

        preferences = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        engine = new TunerEngine(this);

        bindViews();
        restoreInstrument();
        applyInstrument();
        resetReadings();
        showFooter();

        guitarButton.setOnClickListener(v -> chooseInstrument(Instrument.GUITAR));
        bassButton.setOnClickListener(v -> chooseInstrument(Instrument.BASS));
        permissionButton.setOnClickListener(v -> onPermissionButton());
    }

    private void bindViews() {
        statusView = findViewById(R.id.status);
        frequencyView = findViewById(R.id.frequency);
        centsView = findViewById(R.id.cents);
        levelView = findViewById(R.id.level);
        hintView = findViewById(R.id.hint);
        versionView = findViewById(R.id.version);
        guitarButton = findViewById(R.id.instrument_guitar);
        bassButton = findViewById(R.id.instrument_bass);
        permissionTitle = findViewById(R.id.permission_title);
        permissionMessage = findViewById(R.id.permission_message);
        permissionButton = findViewById(R.id.permission_button);
        permissionOverlay = findViewById(R.id.permission_overlay);
        gauge = findViewById(R.id.gauge);
        meter = findViewById(R.id.meter);
    }

    private void showFooter() {
        try {
            String versionName = getPackageManager()
                    .getPackageInfo(getPackageName(), 0).versionName;
            versionView.setText(getString(R.string.footer_credit, versionName,
                    getString(R.string.developer_name)));
        } catch (PackageManager.NameNotFoundException ignored) {
            versionView.setVisibility(View.GONE);
        }
    }

    private void restoreInstrument() {
        String saved = preferences.getString(PREF_INSTRUMENT, Instrument.GUITAR.name());
        try {
            instrument = Instrument.valueOf(saved);
        } catch (IllegalArgumentException ignored) {
            instrument = Instrument.GUITAR;
        }
    }

    private void chooseInstrument(Instrument selected) {
        if (selected == instrument) {
            return;
        }
        instrument = selected;
        preferences.edit().putString(PREF_INSTRUMENT, instrument.name()).apply();
        applyInstrument();
        resetReadings();
    }

    private void applyInstrument() {
        guitarButton.setSelected(instrument == Instrument.GUITAR);
        bassButton.setSelected(instrument == Instrument.BASS);
        hintView.setText(instrument.hintRes);
    }

    @Override
    protected void onResume() {
        super.onResume();
        resumed = true;

        if (hasMicrophonePermission()) {
            hideOverlay();
            startEngine();
        } else {
            engine.stop();
            showPermissionOverlay(false);
        }
    }

    @Override
    protected void onPause() {
        resumed = false;
        engine.stop();
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        engine.stop();
        super.onDestroy();
    }

    private void startEngine() {
        if (!engine.isRunning()) {
            resetReadings();
            engine.start(this);
        }
    }

    private boolean hasMicrophonePermission() {
        return checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                == PackageManager.PERMISSION_GRANTED;
    }

    private void onPermissionButton() {
        if (errorMode) {
            errorMode = false;
            hideOverlay();
            startEngine();
            return;
        }

        if (hasMicrophonePermission()) {
            hideOverlay();
            startEngine();
            return;
        }

        boolean requestedBefore = preferences.getBoolean(PREF_MIC_REQUESTED, false);
        boolean canAskAgain = shouldShowRequestPermissionRationale(Manifest.permission.RECORD_AUDIO);

        if (!requestedBefore || canAskAgain) {
            preferences.edit().putBoolean(PREF_MIC_REQUESTED, true).apply();
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, REQUEST_MICROPHONE);
        } else {
            openAppSettings();
        }
    }

    @Override
    public void onRequestPermissionsResult(
            int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode != REQUEST_MICROPHONE) {
            return;
        }

        boolean granted = grantResults.length > 0
                && grantResults[0] == PackageManager.PERMISSION_GRANTED;

        if (granted) {
            hideOverlay();
            startEngine();
        } else {
            engine.stop();
            boolean blocked = !shouldShowRequestPermissionRationale(Manifest.permission.RECORD_AUDIO);
            showPermissionOverlay(blocked);
        }
    }

    private void openAppSettings() {
        Intent intent = new Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", getPackageName(), null));
        startActivity(intent);
    }

    private void showPermissionOverlay(boolean blocked) {
        errorMode = false;
        permissionTitle.setText(R.string.permission_title);
        permissionMessage.setText(blocked
                ? R.string.permission_blocked_message
                : R.string.permission_message);
        permissionButton.setText(blocked
                ? R.string.permission_settings_button
                : R.string.permission_button);
        permissionOverlay.setVisibility(View.VISIBLE);
    }

    private void showErrorOverlay(String message) {
        errorMode = true;
        permissionTitle.setText(R.string.microphone_error);
        permissionMessage.setText(message);
        permissionButton.setText(R.string.try_again);
        permissionOverlay.setVisibility(View.VISIBLE);
    }

    private void hideOverlay() {
        permissionOverlay.setVisibility(View.GONE);
    }

    @Override
    public void onReading(float dbfs, float frequencyHz, boolean hasPitch) {
        runOnUiThread(() -> {
            if (resumed) {
                updateReadings(dbfs, frequencyHz, hasPitch);
            }
        });
    }

    @Override
    public void onError(String message) {
        runOnUiThread(() -> {
            if (resumed) {
                showErrorOverlay(message);
                Toast.makeText(this, message, Toast.LENGTH_LONG).show();
            }
        });
    }

    private void updateReadings(float dbfs, float frequencyHz, boolean hasPitch) {
        if (dbfs < -100f) {
            dbfs = -100f;
        } else if (dbfs > 0f) {
            dbfs = 0f;
        }

        smoothedDb = smoothedDb < -99.9f ? dbfs : smoothedDb + (dbfs - smoothedDb) * 0.28f;
        levelView.setText(getString(R.string.level_format, smoothedDb));
        meter.setLevel((smoothedDb + 80f) / 80f);

        boolean usable = hasPitch
                && frequencyHz >= instrument.minFrequency
                && frequencyHz <= instrument.maxFrequency;

        if (!usable) {
            showNoPitch();
            return;
        }

        if (smoothedFrequency <= 0f
                || Math.abs(frequencyHz - smoothedFrequency) > smoothedFrequency * 0.15f) {
            smoothedFrequency = frequencyHz;
        } else {
            smoothedFrequency += (frequencyHz - smoothedFrequency) * 0.5f;
        }

        int midiNote = Tuning.midiForFrequency(smoothedFrequency);
        double cents = Tuning.centsForFrequency(smoothedFrequency, midiNote);
        int color = colorForCents(cents);

        showingPitch = true;
        frequencyView.setText(formatFrequency(smoothedFrequency));
        centsView.setText(getString(R.string.cents_format, cents));
        centsView.setTextColor(color);
        statusView.setTextColor(color);

        if (Math.abs(cents) <= IN_TUNE_CENTS) {
            statusView.setText(R.string.status_in_tune);
        } else if (cents < 0) {
            statusView.setText(R.string.status_tune_up);
        } else {
            statusView.setText(R.string.status_tune_down);
        }

        gauge.setReading(true, (float) cents, Tuning.noteName(midiNote));
    }

    private void showNoPitch() {
        if (!showingPitch) {
            return;
        }
        resetReadings();
    }

    private void resetReadings() {
        showingPitch = false;
        smoothedFrequency = 0f;

        statusView.setText(R.string.status_listening);
        statusView.setTextColor(getColor(R.color.text_secondary));
        frequencyView.setText(R.string.placeholder_frequency);
        centsView.setText(R.string.placeholder_cents);
        centsView.setTextColor(getColor(R.color.text_secondary));
        gauge.setReading(false, 0f, getString(R.string.gauge_no_note));
    }

    private int colorForCents(double cents) {
        double absolute = Math.abs(cents);
        if (absolute <= IN_TUNE_CENTS) {
            return getColor(R.color.accent);
        }
        if (absolute <= 20.0) {
            return getColor(R.color.warn);
        }
        return getColor(R.color.error);
    }

    private static String formatFrequency(float frequencyHz) {
        if (frequencyHz >= 1000f) {
            return String.format(Locale.US, "%.0f", frequencyHz);
        }
        if (frequencyHz >= 100f) {
            return String.format(Locale.US, "%.1f", frequencyHz);
        }
        return String.format(Locale.US, "%.2f", frequencyHz);
    }
}
