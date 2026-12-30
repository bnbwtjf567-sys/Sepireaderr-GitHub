package com.sepehr.sepireader;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.HashSet;
import java.util.Set;

/** Ultra-lightweight bookmark & reading position store using SharedPreferences. */
public final class BookmarkStore {
    private final SharedPreferences prefs;

    public BookmarkStore(Context context) {
        this.prefs = context.getSharedPreferences("sepireader_state", Context.MODE_PRIVATE);
    }

    public Set<Integer> getBookmarks(String docKey) {
        Set<String> raw = prefs.getStringSet("bm_" + docKey, null);
        Set<Integer> result = new HashSet<>();
        if (raw != null) {
            for (String s : raw) {
                try { result.add(Integer.parseInt(s)); } catch (NumberFormatException ignored) {}
            }
        }
        return result;
    }

    public boolean toggleBookmark(String docKey, int pageIndex) {
        Set<Integer> current = getBookmarks(docKey);
        boolean added;
        if (current.contains(pageIndex)) {
            current.remove(pageIndex);
            added = false;
        } else {
            current.add(pageIndex);
            added = true;
        }
        Set<String> out = new HashSet<>();
        for (Integer i : current) out.add(String.valueOf(i));
        prefs.edit().putStringSet("bm_" + docKey, out).apply();
        return added;
    }

    public int getLastPage(String docKey) {
        return prefs.getInt("last_" + docKey, 0);
    }

    public void setLastPage(String docKey, int pageIndex) {
        prefs.edit().putInt("last_" + docKey, pageIndex).apply();
    }

    public ThemeEngine.Theme getTheme() {
        String raw = prefs.getString("theme", "WARM");
        try { return ThemeEngine.Theme.valueOf(raw); } catch (Exception e) { return ThemeEngine.Theme.WARM; }
    }

    public void setTheme(ThemeEngine.Theme theme) {
        prefs.edit().putString("theme", theme.name()).apply();
    }
}
