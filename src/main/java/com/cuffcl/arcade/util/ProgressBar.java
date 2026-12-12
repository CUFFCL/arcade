package com.cuffcl.arcade.util;

/** Renders compact text progress bars such as {@code ██████░░░░}. */
public final class ProgressBar {

    public static final char FILLED = '█';
    public static final char EMPTY = '░';

    private ProgressBar() {
    }

    public static String render(int current, int total, int width) {
        if (width <= 0) {
            return "";
        }
        int filled = total <= 0 ? width : (int) Math.round(width * MathUtil.clamp(current / (double) total, 0, 1));
        StringBuilder sb = new StringBuilder(width);
        for (int i = 0; i < width; i++) {
            sb.append(i < filled ? FILLED : EMPTY);
        }
        return sb.toString();
    }

    public static String render(double fraction, int width) {
        return render((int) Math.round(MathUtil.clamp(fraction, 0, 1) * 1000), 1000, width);
    }
}
