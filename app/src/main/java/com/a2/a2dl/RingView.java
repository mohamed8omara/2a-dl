package com.a2.a2dl;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.View;

/**
 * The progress ring in the update card: a track, an arc that fills clockwise from the top with
 * a dot at its head, and the percentage in the middle. At 100% the arc closes and takes the
 * accent colour.
 */
public class RingView extends View {

    private final Paint trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint arcPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dotPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF oval = new RectF();
    private int percent;
    private boolean complete;
    private final float stroke;
    private final float dotRadius;

    public RingView(Context context) {
        this(context, null);
    }

    public RingView(Context context, AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public RingView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        stroke = dp(13);
        dotRadius = dp(6);
        trackPaint.setStyle(Paint.Style.STROKE);
        trackPaint.setStrokeWidth(stroke);
        trackPaint.setColor(withAlpha(context.getColor(R.color.text_muted), 60));
        arcPaint.setStyle(Paint.Style.STROKE);
        arcPaint.setStrokeWidth(stroke);
        arcPaint.setStrokeCap(Paint.Cap.ROUND);
        dotPaint.setStyle(Paint.Style.FILL);
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        textPaint.setTextSize(sp(38));
        applyColors();
    }

    private void applyColors() {
        Context context = getContext();
        int accent = context.getColor(complete ? R.color.brand : R.color.brand);
        arcPaint.setColor(accent);
        dotPaint.setColor(accent);
        textPaint.setColor(context.getColor(complete ? R.color.brand : R.color.text));
    }

    public void setPercent(int value) {
        int clamped = Math.max(0, Math.min(100, value));
        if (clamped == percent && complete == (clamped == 100)) return;
        percent = clamped;
        complete = clamped == 100;
        applyColors();
        invalidate();
    }

    public int getPercent() {
        return percent;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float pad = stroke / 2f + dotRadius;
        float size = Math.min(getWidth(), getHeight());
        float left = (getWidth() - size) / 2f + pad;
        float top = (getHeight() - size) / 2f + pad;
        oval.set(left, top, left + size - 2 * pad, top + size - 2 * pad);

        canvas.drawArc(oval, 0f, 360f, false, trackPaint);
        float sweep = 360f * percent / 100f;
        if (sweep > 0f) {
            canvas.drawArc(oval, -90f, sweep, false, arcPaint);
            if (!complete) {
                double radians = Math.toRadians(-90f + sweep);
                float cx = oval.centerX() + (float) (Math.cos(radians) * oval.width() / 2f);
                float cy = oval.centerY() + (float) (Math.sin(radians) * oval.height() / 2f);
                canvas.drawCircle(cx, cy, dotRadius, dotPaint);
            }
        }
        String label = percent + "%";
        float baseline = oval.centerY() - (textPaint.descent() + textPaint.ascent()) / 2f;
        canvas.drawText(label, oval.centerX(), baseline, textPaint);
    }

    private float dp(float value) {
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value,
                getResources().getDisplayMetrics());
    }

    private float sp(float value) {
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, value,
                getResources().getDisplayMetrics());
    }

    private static int withAlpha(int color, int alpha) {
        return (color & 0x00FFFFFF) | (alpha << 24);
    }
}
