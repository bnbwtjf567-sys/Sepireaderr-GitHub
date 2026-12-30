package com.sepehr.sepireader;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;

import java.util.HashSet;
import java.util.Set;

/**
 * Lightweight video-timeline-style page scrubber for Galaxy Tab 3 (SM-T211).
 * Tap or drag anywhere to jump instantly to any page. Shows bookmark dots.
 */
public class PageScrubberView extends View {
    public interface OnSeekListener {
        void onSeek(int pageIndex);
    }

    private int totalPages = 1;
    private int currentPage = 0;
    private Set<Integer> bookmarks = new HashSet<>();
    private OnSeekListener listener;

    private final Paint trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint thumbPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint thumbStrokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bookmarkPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();

    public PageScrubberView(Context context, AttributeSet attrs) {
        super(context, attrs);
        trackPaint.setColor(Color.argb(45, 30, 26, 22));
        fillPaint.setColor(Color.rgb(230, 128, 51));
        thumbPaint.setColor(Color.WHITE);
        thumbStrokePaint.setStyle(Paint.Style.STROKE);
        thumbStrokePaint.setStrokeWidth(3f);
        thumbStrokePaint.setColor(Color.rgb(218, 117, 42));
        bookmarkPaint.setColor(Color.rgb(255, 149, 0));
    }

    public void setOnSeekListener(OnSeekListener listener) {
        this.listener = listener;
    }

    public void setState(int currentPage, int totalPages, Set<Integer> bookmarks) {
        this.currentPage = Math.max(0, currentPage);
        this.totalPages = Math.max(1, totalPages);
        this.bookmarks = bookmarks != null ? new HashSet<>(bookmarks) : new HashSet<Integer>();
        invalidate();
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (totalPages <= 1) return true;
        float pad = 16f;
        float usable = Math.max(1f, getWidth() - pad * 2f);
        float ratio = Math.max(0f, Math.min(1f, (event.getX() - pad) / usable));
        int idx = Math.round(ratio * (totalPages - 1));
        if (idx != currentPage) {
            currentPage = idx;
            if (listener != null) listener.onSeek(idx);
            invalidate();
        }
        return true;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float pad = 16f;
        float midY = getHeight() * 0.5f;
        float trackH = 8f;
        float trackW = Math.max(1f, getWidth() - pad * 2f);
        float ratio = totalPages > 1 ? (float) currentPage / (float) (totalPages - 1) : 1f;

        rect.set(pad, midY - trackH / 2f, pad + trackW, midY + trackH / 2f);
        canvas.drawRoundRect(rect, trackH / 2f, trackH / 2f, trackPaint);

        rect.set(pad, midY - trackH / 2f, pad + Math.max(trackH, trackW * ratio), midY + trackH / 2f);
        canvas.drawRoundRect(rect, trackH / 2f, trackH / 2f, fillPaint);

        if (totalPages > 1) {
            for (Integer idx : bookmarks) {
                if (idx >= 0 && idx < totalPages) {
                    float bx = pad + ((float) idx / (float) (totalPages - 1)) * trackW;
                    canvas.drawCircle(bx, midY, 5f, bookmarkPaint);
                }
            }
        }

        float thumbX = pad + trackW * ratio;
        canvas.drawCircle(thumbX, midY, 12f, thumbPaint);
        canvas.drawCircle(thumbX, midY, 12f, thumbStrokePaint);
    }
}
