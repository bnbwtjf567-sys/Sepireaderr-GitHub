package com.sepehr.sepireader;

import android.graphics.Color;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.widget.ImageView;

/**
 * Full-page GPU ColorMatrix themes matching macOS Sepireader:
 * Light, Warm, Sepia, Night — tuned for long reading with zero eye strain.
 */
public final class ThemeEngine {
    public enum Theme {
        LIGHT("Light"),
        WARM("Warm"),
        SEPIA("Sepia"),
        NIGHT("Night");

        public final String label;
        Theme(String label) { this.label = label; }

        public Theme next() {
            Theme[] vals = values();
            return vals[(ordinal() + 1) % vals.length];
        }
    }

    public static void apply(Theme theme, ImageView target, android.view.View rootBg) {
        switch (theme) {
            case LIGHT:
                target.setColorFilter(null);
                rootBg.setBackgroundColor(Color.WHITE);
                break;

            case WARM: {
                // Full-page warm ivory paper (strongly cuts harsh blue light)
                ColorMatrix cm = new ColorMatrix(new float[] {
                    0.97f, 0f,    0f,    0f, 3f,
                    0f,    0.87f, 0f,    0f, 2f,
                    0f,    0f,    0.67f, 0f, 0f,
                    0f,    0f,    0f,    1f, 0f
                });
                target.setColorFilter(new ColorMatrixColorFilter(cm));
                rootBg.setBackgroundColor(Color.rgb(247, 222, 171));
                break;
            }

            case SEPIA: {
                // Full-page aged-book sepia tint
                ColorMatrix sepia = new ColorMatrix();
                sepia.setSaturation(0.35f);
                ColorMatrix warm = new ColorMatrix(new float[] {
                    0.90f, 0.05f, 0f,    0f, 10f,
                    0.02f, 0.78f, 0f,    0f, 6f,
                    0f,    0.02f, 0.58f, 0f, 2f,
                    0f,    0f,    0f,    1f, 0f
                });
                sepia.postConcat(warm);
                target.setColorFilter(new ColorMatrixColorFilter(sepia));
                rootBg.setBackgroundColor(Color.rgb(227, 199, 150));
                break;
            }

            case NIGHT: {
                // Full-page inverted dark mode softened to warm charcoal + cream text
                ColorMatrix invert = new ColorMatrix(new float[] {
                    -0.80f, 0f,     0f,     0f, 228f,
                     0f,   -0.77f,  0f,     0f, 222f,
                     0f,    0f,    -0.72f,  0f, 208f,
                     0f,    0f,     0f,     1f, 0f
                });
                target.setColorFilter(new ColorMatrixColorFilter(invert));
                rootBg.setBackgroundColor(Color.rgb(28, 25, 22));
                break;
            }
        }
    }
}
