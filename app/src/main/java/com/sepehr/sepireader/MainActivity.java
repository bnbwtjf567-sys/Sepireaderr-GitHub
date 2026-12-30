package com.sepehr.sepireader;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.pdf.PdfRenderer;
import android.database.Cursor;
import android.net.Uri;
import android.provider.OpenableColumns;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.ParcelFileDescriptor;
import android.view.View;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;

/**
 * Sepireader for Samsung Galaxy Tab 3 7.0 (SM-T211).
 * Lightweight, zero-bloat native reader with auto-hiding controls,
 * full-page ColorMatrix eye-comfort themes, freehand marker highlighter,
 * typed notes, bookmarks, and quick video-style page scrubber.
 */
public class MainActivity extends Activity {
    private static final int REQ_OPEN_PDF = 1001;

    private View rootContainer;
    private ImageView pdfPageView;
    private AnnotationOverlayView annotationOverlay;
    private View topToolbar;
    private View bottomBar;
    private TextView emptyHint;
    private TextView txtCurrentPage;
    private TextView txtTotalPages;
    private PageScrubberView pageScrubber;
    private Button btnTheme;
    private Button btnBookmark;

    private BookmarkStore store;
    private ThemeEngine.Theme currentTheme;
    private String currentDocKey = "";
    private int currentPageIndex = 0;
    private int totalPages = 0;
    private boolean barsVisible = true;

    private ParcelFileDescriptor fileDescriptor;
    private PdfRenderer pdfRenderer;
    private Bitmap currentBitmap;

    private final Handler hideHandler = new Handler();
    private final Runnable hideRunnable = () -> setBarsVisible(false);

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        store = new BookmarkStore(this);
        currentTheme = store.getTheme();

        rootContainer = findViewById(R.id.rootContainer);
        pdfPageView = findViewById(R.id.pdfPageView);
        annotationOverlay = findViewById(R.id.annotationOverlay);
        topToolbar = findViewById(R.id.topToolbar);
        bottomBar = findViewById(R.id.bottomBar);
        emptyHint = findViewById(R.id.emptyHint);
        txtCurrentPage = findViewById(R.id.txtCurrentPage);
        txtTotalPages = findViewById(R.id.txtTotalPages);
        pageScrubber = findViewById(R.id.pageScrubber);
        btnTheme = findViewById(R.id.btnTheme);
        btnBookmark = findViewById(R.id.btnBookmark);

        applyTheme();

        findViewById(R.id.btnOpen).setOnClickListener(v -> openFilePicker());
        emptyHint.setOnClickListener(v -> openFilePicker());
        findViewById(R.id.btnSelect).setOnClickListener(v -> {
            annotationOverlay.setMode(AnnotationOverlayView.Mode.READ);
            Toast.makeText(this, "Read mode", Toast.LENGTH_SHORT).show();
        });
        findViewById(R.id.btnMarker).setOnClickListener(v -> {
            annotationOverlay.setMode(AnnotationOverlayView.Mode.MARKER);
            Toast.makeText(this, "Marker active", Toast.LENGTH_SHORT).show();
        });
        findViewById(R.id.btnNote).setOnClickListener(v -> {
            annotationOverlay.setMode(AnnotationOverlayView.Mode.NOTE);
            Toast.makeText(this, "Tap page to add note", Toast.LENGTH_SHORT).show();
        });
        findViewById(R.id.btnUndo).setOnClickListener(v -> annotationOverlay.undo());

        btnTheme.setOnClickListener(v -> {
            currentTheme = currentTheme.next();
            store.setTheme(currentTheme);
            applyTheme();
            scheduleHide();
        });

        btnBookmark.setOnClickListener(v -> {
            if (currentDocKey.isEmpty()) return;
            boolean added = store.toggleBookmark(currentDocKey, currentPageIndex);
            refreshBookmarkUI();
            Toast.makeText(this, added ? "Bookmarked page " + (currentPageIndex + 1) : "Bookmark removed", Toast.LENGTH_SHORT).show();
        });

        findViewById(R.id.btnBookmarksList).setOnClickListener(v -> showBookmarksDialog());

        pageScrubber.setOnSeekListener(idx -> {
            showPage(idx);
            scheduleHide();
        });

        annotationOverlay.setOnTapReadListener(new AnnotationOverlayView.OnTapReadListener() {
            @Override
            public void onTapCenter() {
                setBarsVisible(!barsVisible);
                if (barsVisible) scheduleHide();
            }

            @Override
            public void onSwipePage(boolean next) {
                showPage(currentPageIndex + (next ? 1 : -1));
            }
        });

        // Handle direct PDF open intent
        if (getIntent() != null && getIntent().getData() != null) {
            openPdfUri(getIntent().getData());
        }
    }

    private void applyTheme() {
        btnTheme.setText(currentTheme.label);
        ThemeEngine.apply(currentTheme, pdfPageView, rootContainer);
    }

    private void setBarsVisible(boolean visible) {
        barsVisible = visible;
        float alpha = visible ? 1f : 0f;
        topToolbar.animate().alpha(alpha).setDuration(200).start();
        bottomBar.animate().alpha(alpha).setDuration(200).start();
        topToolbar.setVisibility(visible ? View.VISIBLE : View.INVISIBLE);
        bottomBar.setVisibility(visible ? View.VISIBLE : View.INVISIBLE);
    }

    private void scheduleHide() {
        hideHandler.removeCallbacks(hideRunnable);
        if (totalPages > 0) {
            hideHandler.postDelayed(hideRunnable, 2600);
        }
    }

    private void openFilePicker() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("application/pdf");
        startActivityForResult(intent, REQ_OPEN_PDF);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_OPEN_PDF && resultCode == RESULT_OK && data != null && data.getData() != null) {
            openPdfUri(data.getData());
        }
    }

    private void openPdfUri(Uri uri) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.LOLLIPOP) {
            Toast.makeText(this, "On Android 4.4 KitKat, link MuPDF JNI module (see README-SM-T211.md).", Toast.LENGTH_LONG).show();
            return;
        }
        closePdf();
        try {
            fileDescriptor = getContentResolver().openFileDescriptor(uri, "r");
            if (fileDescriptor == null) return;
            pdfRenderer = new PdfRenderer(fileDescriptor);
            totalPages = pdfRenderer.getPageCount();
            currentDocKey = resolveStableDocKey(uri);
            emptyHint.setVisibility(View.GONE);
            int lastPage = store.getLastPage(currentDocKey);
            showPage(lastPage);
            if (lastPage > 0) {
                Toast.makeText(this, "Resumed page " + (lastPage + 1), Toast.LENGTH_SHORT).show();
            }
            scheduleHide();
        } catch (Exception e) {
            Toast.makeText(this, "Could not open PDF: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private void showPage(int index) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.LOLLIPOP || pdfRenderer == null || totalPages == 0) return;
        int clamped = Math.max(0, Math.min(totalPages - 1, index));
        currentPageIndex = clamped;

        PdfRenderer.Page page = pdfRenderer.openPage(clamped);
        // Scale carefully to screen width to stay under 1GB RAM budget on SM-T211
        int targetW = Math.max(480, getResources().getDisplayMetrics().widthPixels);
        int targetH = (int) ((float) targetW * page.getHeight() / Math.max(1, page.getWidth()));

        if (currentBitmap != null && !currentBitmap.isRecycled()) {
            currentBitmap.recycle();
        }
        currentBitmap = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888);
        currentBitmap.eraseColor(Color.WHITE);
        page.render(currentBitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
        page.close();

        pdfPageView.setImageBitmap(currentBitmap);
        annotationOverlay.setCurrentPage(clamped);
        txtCurrentPage.setText(String.valueOf(clamped + 1));
        txtTotalPages.setText(String.valueOf(totalPages));
        store.setLastPage(currentDocKey, clamped);
        refreshBookmarkUI();
    }

    private void refreshBookmarkUI() {
        Set<Integer> bms = currentDocKey.isEmpty() ? java.util.Collections.<Integer>emptySet() : store.getBookmarks(currentDocKey);
        pageScrubber.setState(currentPageIndex, totalPages, bms);
        btnBookmark.setText(bms.contains(currentPageIndex) ? "★" : "☆");
    }

    private void showBookmarksDialog() {
        if (currentDocKey.isEmpty()) return;
        List<Integer> list = new ArrayList<>(store.getBookmarks(currentDocKey));
        Collections.sort(list);
        if (list.isEmpty()) {
            Toast.makeText(this, "No bookmarks yet", Toast.LENGTH_SHORT).show();
            return;
        }
        String[] labels = new String[list.size()];
        for (int i = 0; i < list.size(); i++) labels[i] = "Page " + (list.get(i) + 1);
        new AlertDialog.Builder(this)
                .setTitle("Bookmarks")
                .setItems(labels, (d, which) -> showPage(list.get(which)))
                .show();
    }

    private void closePdf() {
        if (currentBitmap != null && !currentBitmap.isRecycled()) {
            currentBitmap.recycle();
            currentBitmap = null;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP && pdfRenderer != null) {
            pdfRenderer.close();
            pdfRenderer = null;
        }
        if (fileDescriptor != null) {
            try { fileDescriptor.close(); } catch (Exception ignored) {}
            fileDescriptor = null;
        }
    }

    private String resolveStableDocKey(Uri uri) {
        String name = null;
        long size = -1;
        Cursor cursor = null;
        try {
            cursor = getContentResolver().query(uri, new String[] {
                OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE
            }, null, null, null);
            if (cursor != null && cursor.moveToFirst()) {
                int nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                int sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE);
                if (nameIdx >= 0) name = cursor.getString(nameIdx);
                if (sizeIdx >= 0) size = cursor.getLong(sizeIdx);
            }
        } catch (Exception ignored) {
        } finally {
            if (cursor != null) cursor.close();
        }
        if (name != null && !name.isEmpty()) {
            return name + "_" + size;
        }
        return uri.toString();
    }

    private void persistCurrentPage() {
        if (!currentDocKey.isEmpty() && totalPages > 0) {
            store.setLastPage(currentDocKey, currentPageIndex);
        }
    }

    @Override
    protected void onPause() {
        persistCurrentPage();
        super.onPause();
    }

    @Override
    protected void onStop() {
        persistCurrentPage();
        super.onStop();
    }

    @Override
    protected void onDestroy() {
        persistCurrentPage();
        closePdf();
        super.onDestroy();
    }
}
