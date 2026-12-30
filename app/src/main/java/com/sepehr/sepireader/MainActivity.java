package com.sepehr.sepireader;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import android.view.View;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import com.shockwave.pdfium.PdfDocument;
import com.shockwave.pdfium.PdfiumCore;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;

/**
 * Sepireader for Samsung Galaxy Tab 3 7.0 (SM-T211, Android 4.4.2 KitKat).
 * Uses built-in PDFium native engine (armeabi-v7a) so no external PDF reader is required.
 * Includes auto-hiding controls, full-page ColorMatrix eye-comfort themes,
 * freehand marker highlighter, typed notes, bookmarks, and quick video-style page scrubber.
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

    private PdfiumCore pdfiumCore;
    private PdfDocument pdfDocument;
    private ParcelFileDescriptor fileDescriptor;
    private Bitmap currentBitmap;

    private final Handler hideHandler = new Handler();
    private final Runnable hideRunnable = () -> setBarsVisible(false);

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        store = new BookmarkStore(this);
        currentTheme = store.getTheme();
        pdfiumCore = new PdfiumCore(this);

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

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        if (intent != null && intent.getData() != null) {
            openPdfUri(intent.getData());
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
        Intent intent;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.KITKAT) {
            intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        } else {
            intent = new Intent(Intent.ACTION_GET_CONTENT);
        }
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("application/pdf");
        try {
            startActivityForResult(intent, REQ_OPEN_PDF);
        } catch (Exception e) {
            Intent fallback = new Intent(Intent.ACTION_GET_CONTENT);
            fallback.addCategory(Intent.CATEGORY_OPENABLE);
            fallback.setType("application/pdf");
            try {
                startActivityForResult(fallback, REQ_OPEN_PDF);
            } catch (Exception ex) {
                Toast.makeText(this, "No file picker found on device", Toast.LENGTH_LONG).show();
            }
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_OPEN_PDF && resultCode == RESULT_OK && data != null && data.getData() != null) {
            openPdfUri(data.getData());
        }
    }

    private void openPdfUri(Uri uri) {
        closePdf();
        try {
            fileDescriptor = getContentResolver().openFileDescriptor(uri, "r");
            if (fileDescriptor == null) {
                Toast.makeText(this, "Could not open PDF file descriptor", Toast.LENGTH_LONG).show();
                return;
            }
            pdfDocument = pdfiumCore.newDocument(fileDescriptor);
            totalPages = pdfiumCore.getPageCount(pdfDocument);
            if (totalPages <= 0) {
                closePdf();
                Toast.makeText(this, "PDF has no readable pages", Toast.LENGTH_LONG).show();
                return;
            }
            currentDocKey = resolveStableDocKey(uri);
            emptyHint.setVisibility(View.GONE);
            int lastPage = store.getLastPage(currentDocKey);
            showPage(lastPage);
            if (lastPage > 0) {
                Toast.makeText(this, "Resumed page " + (lastPage + 1), Toast.LENGTH_SHORT).show();
            }
            scheduleHide();
        } catch (Exception e) {
            closePdf();
            Toast.makeText(this, "Could not open PDF: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private void showPage(int index) {
        if (pdfDocument == null || totalPages <= 0) return;
        int clamped = Math.max(0, Math.min(totalPages - 1, index));
        currentPageIndex = clamped;

        try {
            pdfiumCore.openPage(pdfDocument, clamped);
            int pageW = Math.max(1, pdfiumCore.getPageWidthPoint(pdfDocument, clamped));
            int pageH = Math.max(1, pdfiumCore.getPageHeightPoint(pdfDocument, clamped));

            // Scale carefully to screen width and use RGB_565 to stay safely inside
            // SM-T211's 1GB RAM budget (half the memory of ARGB_8888).
            int targetW = Math.max(480, Math.min(1024, getResources().getDisplayMetrics().widthPixels));
            int targetH = (int) ((float) targetW * pageH / pageW);
            targetH = Math.max(320, Math.min(2048, targetH));

            if (currentBitmap != null && !currentBitmap.isRecycled()) {
                currentBitmap.recycle();
                currentBitmap = null;
            }
            currentBitmap = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.RGB_565);
            currentBitmap.eraseColor(Color.WHITE);
            pdfiumCore.renderPageBitmap(pdfDocument, currentBitmap, clamped, 0, 0, targetW, targetH, true);

            pdfPageView.setImageBitmap(currentBitmap);
            annotationOverlay.setCurrentPage(clamped);
            txtCurrentPage.setText(String.valueOf(clamped + 1));
            txtTotalPages.setText(String.valueOf(totalPages));
            store.setLastPage(currentDocKey, clamped);
            refreshBookmarkUI();
        } catch (OutOfMemoryError oom) {
            if (currentBitmap != null && !currentBitmap.isRecycled()) {
                currentBitmap.recycle();
                currentBitmap = null;
            }
            Toast.makeText(this, "Out of memory rendering page " + (clamped + 1), Toast.LENGTH_SHORT).show();
        } catch (Exception e) {
            Toast.makeText(this, "Error rendering page: " + e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    private void refreshBookmarkUI() {
        Set<Integer> bms = currentDocKey.isEmpty()
                ? Collections.<Integer>emptySet()
                : store.getBookmarks(currentDocKey);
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
            pdfPageView.setImageBitmap(null);
            currentBitmap.recycle();
            currentBitmap = null;
        }
        if (pdfDocument != null) {
            try { pdfiumCore.closeDocument(pdfDocument); } catch (Exception ignored) {}
            pdfDocument = null;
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
