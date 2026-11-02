package com.freetune.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.View;

/**
 * The tuning bar. The closest note sits in a pill at the centre of the scale,
 * and a needle moves left (flat) or right (sharp).
 */
public final class TunerGaugeView extends View {

    private static final float RANGE_CENTS = 50f;
    private static final float IN_TUNE_CENTS = 5f;
    private static final float WARN_CENTS = 20f;

    private static final String[] TICK_LABELS = {"-50", "-25", "0", "+25", "+50"};

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint labelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint notePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();

    private final int accent;
    private final int warn;
    private final int error;
    private final int textPrimary;
    private final int textSecondary;
    private final int textMuted;
    private final int trackColor;
    private final int pillColor;
    private final int pillStroke;

    private final String closestNoteLabel;
    private final String flatLabel;
    private final String sharpLabel;

    private String note = "—";
    private boolean hasPitch;
    private float targetCents;
    private float currentCents;
    private boolean animating;

    private final Runnable animation = new Runnable() {
        @Override
        public void run() {
            float difference = targetCents - currentCents;
            if (Math.abs(difference) < 0.12f) {
                currentCents = targetCents;
                animating = false;
                invalidate();
                return;
            }
            currentCents += difference * 0.30f;
            invalidate();
            postOnAnimation(this);
        }
    };

    public TunerGaugeView(Context context) {
        this(context, null);
    }

    public TunerGaugeView(Context context, AttributeSet attrs) {
        super(context, attrs);

        accent = context.getColor(R.color.accent);
        warn = context.getColor(R.color.warn);
        error = context.getColor(R.color.error);
        textPrimary = context.getColor(R.color.text_primary);
        textSecondary = context.getColor(R.color.text_secondary);
        textMuted = context.getColor(R.color.text_muted);
        trackColor = context.getColor(R.color.surface_2);
        pillColor = context.getColor(R.color.surface);
        pillStroke = context.getColor(R.color.stroke);

        closestNoteLabel = context.getString(R.string.closest_note);
        flatLabel = context.getString(R.string.gauge_flat);
        sharpLabel = context.getString(R.string.gauge_sharp);

        labelPaint.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        notePaint.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        notePaint.setTextAlign(Paint.Align.CENTER);
    }

    /**
     * @param hasPitch whether a usable frequency is being shown
     * @param cents    offset from the closest note, in cents
     * @param note     closest note name such as "E2"
     */
    public void setReading(boolean hasPitch, float cents, String note) {
        String newNote = note == null ? "—" : note;
        boolean noteChanged = !newNote.equals(this.note);
        boolean hadPitch = this.hasPitch;

        this.note = newNote;
        this.hasPitch = hasPitch;

        if (!hasPitch) {
            targetCents = 0f;
            currentCents = 0f;
            animating = false;
            setContentDescription(getContext().getString(R.string.gauge_description_note, newNote));
            invalidate();
            return;
        }

        float clamped = Math.max(-RANGE_CENTS, Math.min(RANGE_CENTS, cents));
        targetCents = clamped;

        if (!hadPitch || noteChanged) {
            currentCents = clamped;
            animating = false;
            invalidate();
        } else if (!animating) {
            animating = true;
            postOnAnimation(animation);
        }

        String direction = cents >= 0f
                ? getContext().getString(R.string.sharp)
                : getContext().getString(R.string.flat);
        setContentDescription(getContext().getString(
                R.string.gauge_description_cents, newNote, Math.abs(cents), direction));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);

        final float width = getWidth();
        final float centreX = width / 2f;
        final float side = dp(18f);
        final float trackLeft = side;
        final float trackRight = width - side;
        final float halfWidth = (trackRight - trackLeft) / 2f;
        final float trackTop = dp(86f);
        final float trackHeight = dp(18f);
        final float trackCentreY = trackTop + trackHeight / 2f;

        drawCaption(canvas, centreX);
        drawNotePill(canvas, centreX);
        drawDirectionLabels(canvas, trackLeft, trackRight);
        drawTrack(canvas, trackLeft, trackRight, trackTop, trackHeight, halfWidth, centreX);
        drawTicks(canvas, trackTop, trackHeight, halfWidth, centreX, trackCentreY);
        drawTickLabels(canvas, halfWidth, centreX);
        drawNeedle(canvas, trackLeft, trackRight, trackTop, trackHeight,
                halfWidth, centreX, trackCentreY);
    }

    private void drawCaption(Canvas canvas, float centreX) {
        labelPaint.setTextSize(sp(9f));
        labelPaint.setLetterSpacing(0.18f);
        labelPaint.setTextAlign(Paint.Align.CENTER);
        labelPaint.setColor(textMuted);
        canvas.drawText(closestNoteLabel, centreX, dp(11f), labelPaint);
        labelPaint.setLetterSpacing(0f);
    }

    private void drawNotePill(Canvas canvas, float centreX) {
        notePaint.setTextSize(sp(25f));
        float textWidth = notePaint.measureText(note);
        float pillWidth = Math.max(dp(78f), textWidth + dp(36f));
        float pillHeight = dp(42f);
        float pillTop = dp(20f);

        rect.set(centreX - pillWidth / 2f, pillTop,
                centreX + pillWidth / 2f, pillTop + pillHeight);

        paint.setStyle(Paint.Style.FILL);
        paint.setColor(pillColor);
        canvas.drawRoundRect(rect, pillHeight / 2f, pillHeight / 2f, paint);

        int stateColor = hasPitch ? colorForCents(targetCents) : textMuted;
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(dp(1.2f));
        paint.setColor(withAlpha(stateColor, hasPitch ? 150 : 80));
        canvas.drawRoundRect(rect, pillHeight / 2f, pillHeight / 2f, paint);

        if (hasPitch) {
            boolean inTune = Math.abs(targetCents) <= IN_TUNE_CENTS;
            notePaint.setColor(inTune ? accent : textPrimary);
        } else {
            notePaint.setColor(textSecondary);
        }

        Paint.FontMetrics metrics = notePaint.getFontMetrics();
        float textY = pillTop + pillHeight / 2f - (metrics.ascent + metrics.descent) / 2f;
        canvas.drawText(note, centreX, textY, notePaint);
    }

    private void drawDirectionLabels(Canvas canvas, float trackLeft, float trackRight) {
        labelPaint.setTextSize(sp(9f));
        labelPaint.setLetterSpacing(0.14f);
        labelPaint.setColor(textMuted);
        labelPaint.setTextAlign(Paint.Align.LEFT);
        canvas.drawText(flatLabel, trackLeft, dp(78f), labelPaint);
        labelPaint.setTextAlign(Paint.Align.RIGHT);
        canvas.drawText(sharpLabel, trackRight, dp(78f), labelPaint);
        labelPaint.setLetterSpacing(0f);
    }

    private void drawTrack(Canvas canvas, float left, float right, float top,
                           float height, float halfWidth, float centreX) {
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(null);
        paint.setColor(trackColor);
        rect.set(left, top, right, top + height);
        canvas.drawRoundRect(rect, height / 2f, height / 2f, paint);

        float zoneHalfWidth = halfWidth * (IN_TUNE_CENTS / RANGE_CENTS);
        rect.set(centreX - zoneHalfWidth, top, centreX + zoneHalfWidth, top + height);
        paint.setColor(withAlpha(accent, 52));
        canvas.drawRoundRect(rect, height / 2f, height / 2f, paint);
    }

    private void drawTicks(Canvas canvas, float top, float height,
                           float halfWidth, float centreX, float centreY) {
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);

        for (int cents = -50; cents <= 50; cents += 5) {
            boolean major = cents % 25 == 0;
            boolean centre = cents == 0;
            float x = centreX + halfWidth * (cents / RANGE_CENTS);
            float tickHeight = major ? dp(10f) : dp(5f);

            int color;
            if (centre) {
                color = hasPitch && Math.abs(targetCents) <= IN_TUNE_CENTS
                        ? withAlpha(accent, 220)
                        : withAlpha(0xFFFFFF, 80);
            } else if (major) {
                color = withAlpha(0xFFFFFF, 55);
            } else {
                color = withAlpha(0xFFFFFF, 28);
            }

            paint.setColor(color);
            paint.setStrokeWidth(major ? dp(1.4f) : dp(1f));
            canvas.drawLine(x, centreY - tickHeight / 2f, x, centreY + tickHeight / 2f, paint);
        }
        paint.setStrokeCap(Paint.Cap.BUTT);
    }

    private void drawTickLabels(Canvas canvas, float halfWidth, float centreX) {
        labelPaint.setTextSize(sp(9.5f));
        labelPaint.setLetterSpacing(0.02f);
        labelPaint.setTextAlign(Paint.Align.CENTER);

        for (int i = 0; i < TICK_LABELS.length; i++) {
            int cents = -50 + i * 25;
            float x = centreX + halfWidth * (cents / RANGE_CENTS);
            boolean inTune = cents == 0 && hasPitch && Math.abs(targetCents) <= IN_TUNE_CENTS;
            labelPaint.setColor(inTune ? accent : textMuted);
            canvas.drawText(TICK_LABELS[i], x, dp(124f), labelPaint);
        }
        labelPaint.setLetterSpacing(0f);
    }

    private void drawNeedle(Canvas canvas, float left, float right, float top,
                            float height, float halfWidth, float centreX, float centreY) {
        if (!hasPitch) {
            return;
        }

        float x = centreX + halfWidth * (currentCents / RANGE_CENTS);
        x = Math.max(left, Math.min(right, x));
        int needleColor = colorForCents(currentCents);

        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeWidth(dp(9f));
        paint.setColor(withAlpha(needleColor, 42));
        canvas.drawLine(x, top - dp(4f), x, top + height + dp(4f), paint);

        paint.setStrokeWidth(dp(2.5f));
        paint.setColor(needleColor);
        canvas.drawLine(x, top - dp(4f), x, top + height + dp(4f), paint);
        paint.setStrokeCap(Paint.Cap.BUTT);

        paint.setStyle(Paint.Style.FILL);
        paint.setColor(needleColor);
        canvas.drawCircle(x, centreY, dp(9f), paint);

        paint.setColor(getContext().getColor(R.color.bg_deep));
        canvas.drawCircle(x, centreY, dp(4.6f), paint);

        paint.setColor(needleColor);
        canvas.drawCircle(x, centreY, dp(1.8f), paint);
    }

    private int colorForCents(float cents) {
        float absolute = Math.abs(cents);
        if (absolute <= IN_TUNE_CENTS) {
            return accent;
        }
        if (absolute <= WARN_CENTS) {
            return warn;
        }
        return error;
    }

    private static int withAlpha(int color, int alpha) {
        return (color & 0x00FFFFFF) | ((alpha & 0xFF) << 24);
    }

    private float dp(float value) {
        return value * getResources().getDisplayMetrics().density;
    }

    private float sp(float value) {
        return TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_SP, value, getResources().getDisplayMetrics());
    }
}
