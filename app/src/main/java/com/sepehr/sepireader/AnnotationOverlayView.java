package com.sepehr.sepireader;

import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;
import android.widget.EditText;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Lightweight vector freehand marker highlighter (works on text AND scanned/image PDFs)
 * plus crisp typed notes (Persian RTL & English LTR) stored per page.
 * Avoids heavy blend modes so it NEVER blacks out on older ARMv7 GPUs (SM-T211).
 */
public class AnnotationOverlayView extends View {
    public enum Mode { READ, MARKER, NOTE }

    public interface OnTapReadListener {
        void onTapCenter();
        void onSwipePage(boolean next);
    }

    private static class Stroke {
        final Path path = new Path();
        final int color;
        final float width;
        Stroke(int color, float width) {
            this.color = color;
            this.width = width;
        }
    }

    private static class TextNote {
        float x, y;
        String text;
        TextNote(float x, float y, String text) {
            this.x = x;
            this.y = y;
            this.text = text;
        }
    }

    private Mode mode = Mode.READ;
    private int currentPage = 0;
    private int activeColor = Color.argb(90, 255, 224, 42);
    private float activeWidth = 22f;

    private final Map<Integer, List<Stroke>> pageStrokes = new HashMap<>();
    private final Map<Integer, List<TextNote>> pageNotes = new HashMap<>();

    private Stroke currentStroke = null;
    private float downX = 0f, downY = 0f;
    private OnTapReadListener readListener;

    private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint noteBgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint noteBorderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint noteTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF noteRect = new RectF();

    public AnnotationOverlayView(Context context, AttributeSet attrs) {
        super(context, attrs);
        strokePaint.setStyle(Paint.Style.STROKE);
        strokePaint.setStrokeCap(Paint.Cap.ROUND);
        strokePaint.setStrokeJoin(Paint.Join.ROUND);

        noteBgPaint.setColor(Color.argb(242, 255, 251, 235));
        noteBorderPaint.setStyle(Paint.Style.STROKE);
        noteBorderPaint.setStrokeWidth(2f);
        noteBorderPaint.setColor(Color.argb(180, 204, 168, 76));

        noteTextPaint.setColor(Color.rgb(30, 26, 22));
        noteTextPaint.setTextSize(26f);
    }

    public void setMode(Mode mode) { this.mode = mode; }
    public void setCurrentPage(int page) { this.currentPage = page; invalidate(); }
    public void setOnTapReadListener(OnTapReadListener l) { this.readListener = l; }

    public void undo() {
        List<Stroke> strokes = pageStrokes.get(currentPage);
        if (strokes != null && !strokes.isEmpty()) {
            strokes.remove(strokes.size() - 1);
            invalidate();
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        float x = event.getX();
        float y = event.getY();

        if (mode == Mode.READ) {
            if (event.getAction() == MotionEvent.ACTION_DOWN) {
                downX = x;
                downY = y;
            } else if (event.getAction() == MotionEvent.ACTION_UP) {
                float dx = x - downX;
                float dy = y - downY;
                if (Math.abs(dx) > 90 && Math.abs(dx) > Math.abs(dy)) {
                    if (readListener != null) readListener.onSwipePage(dx < 0);
                } else if (Math.abs(dx) < 18 && Math.abs(dy) < 18) {
                    if (readListener != null) readListener.onTapCenter();
                }
            }
            return true;
        }

        if (mode == Mode.MARKER) {
            switch (event.getAction()) {
                case MotionEvent.ACTION_DOWN:
                    currentStroke = new Stroke(activeColor, activeWidth);
                    currentStroke.path.moveTo(x, y);
                    getStrokes(currentPage).add(currentStroke);
                    invalidate();
                    return true;
                case MotionEvent.ACTION_MOVE:
                    if (currentStroke != null) {
                        currentStroke.path.lineTo(x, y);
                        invalidate();
                    }
                    return true;
                case MotionEvent.ACTION_UP:
                    currentStroke = null;
                    return true;
            }
        }

        if (mode == Mode.NOTE && event.getAction() == MotionEvent.ACTION_UP) {
            showNoteDialog(x, y);
            return true;
        }

        return super.onTouchEvent(event);
    }

    private void showNoteDialog(final float x, final float y) {
        final EditText input = new EditText(getContext());
        input.setHint("Write a note...");
        new AlertDialog.Builder(getContext())
                .setTitle("Add Note")
                .setView(input)
                .setPositiveButton("Save", (d, w) -> {
                    String txt = input.getText().toString().trim();
                    if (!txt.isEmpty()) {
                        getNotes(currentPage).add(new TextNote(x, y, txt));
                        invalidate();
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private List<Stroke> getStrokes(int page) {
        List<Stroke> list = pageStrokes.get(page);
        if (list == null) {
            list = new ArrayList<>();
            pageStrokes.put(page, list);
        }
        return list;
    }

    private List<TextNote> getNotes(int page) {
        List<TextNote> list = pageNotes.get(page);
        if (list == null) {
            list = new ArrayList<>();
            pageNotes.put(page, list);
        }
        return list;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        List<Stroke> strokes = pageStrokes.get(currentPage);
        if (strokes != null) {
            for (Stroke s : strokes) {
                strokePaint.setColor(s.color);
                strokePaint.setStrokeWidth(s.width);
                canvas.drawPath(s.path, strokePaint);
            }
        }

        List<TextNote> notes = pageNotes.get(currentPage);
        if (notes != null) {
            for (TextNote n : notes) {
                float textW = noteTextPaint.measureText(n.text);
                float padX = 16f, padY = 12f;
                noteRect.set(n.x, n.y, n.x + textW + padX * 2f, n.y + 38f + padY);
                canvas.drawRoundRect(noteRect, 12f, 12f, noteBgPaint);
                canvas.drawRoundRect(noteRect, 12f, 12f, noteBorderPaint);
                canvas.drawText(n.text, n.x + padX, n.y + 34f, noteTextPaint);
            }
        }
    }
}
