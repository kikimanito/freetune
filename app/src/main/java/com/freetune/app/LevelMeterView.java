package com.freetune.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.View;

/**
 * Thin input-level meter. The gradient goes from green through amber to red so
 * hot signals are obvious at a glance.
 */
public final class LevelMeterView extends View {

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final int trackColor;
    private final int[] gradientColors;
    private LinearGradient gradient;
    private float level;

    public LevelMeterView(Context context) {
        this(context, null);
    }

    public LevelMeterView(Context context, AttributeSet attrs) {
        super(context, attrs);
        trackColor = context.getColor(R.color.surface_2);
        gradientColors = new int[]{
                context.getColor(R.color.accent),
                context.getColor(R.color.accent),
                context.getColor(R.color.warn),
                context.getColor(R.color.error)
        };
        paint.setStyle(Paint.Style.FILL);
    }

    /**
     * @param level 0 for silence, 1 for full scale
     */
    public void setLevel(float level) {
        float clamped = Math.max(0f, Math.min(1f, level));
        if (Math.abs(clamped - this.level) < 0.002f) {
            return;
        }
        this.level = clamped;
        invalidate();
    }

    @Override
    protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
        super.onSizeChanged(width, height, oldWidth, oldHeight);
        if (width > 0) {
            gradient = new LinearGradient(
                    0f, 0f, width, 0f,
                    gradientColors,
                    new float[]{0f, 0.55f, 0.80f, 1f},
                    Shader.TileMode.CLAMP);
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);

        float width = getWidth();
        float height = getHeight();
        float radius = height / 2f;

        paint.setShader(null);
        paint.setColor(trackColor);
        rect.set(0f, 0f, width, height);
        canvas.drawRoundRect(rect, radius, radius, paint);

        if (level <= 0.001f) {
            return;
        }

        float filled = Math.max(height, width * level);
        paint.setShader(gradient);
        rect.set(0f, 0f, filled, height);
        canvas.drawRoundRect(rect, radius, radius, paint);
        paint.setShader(null);
    }
}
