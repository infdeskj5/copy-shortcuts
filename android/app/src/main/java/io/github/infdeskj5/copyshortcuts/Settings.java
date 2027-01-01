package io.github.infdeskj5.copyshortcuts;

import android.content.Context;
import android.content.SharedPreferences;

/** Preferências da tela: atalhos por linha, grade alinhada embaixo e último navegador escolhido. */
final class Settings {

    static final int MIN_COLUMNS = 1, MAX_COLUMNS = 6, DEFAULT_COLUMNS = 3;

    private static final String PREFS = "settings";

    private Settings() {}

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    static int columns(Context c) {
        int n = prefs(c).getInt("columns", DEFAULT_COLUMNS);
        return Math.max(MIN_COLUMNS, Math.min(MAX_COLUMNS, n));
    }

    static void setColumns(Context c, int n) {
        prefs(c).edit().putInt("columns", n).apply();
    }

    /** Atalhos no fundo da tela, rolando para cima. */
    static boolean bottomAligned(Context c) {
        return prefs(c).getBoolean("bottom_aligned", false);
    }

    static void setBottomAligned(Context c, boolean on) {
        prefs(c).edit().putBoolean("bottom_aligned", on).apply();
    }

    /** Navegador pré-selecionado em atalhos novos: no início o padrão (""), depois o último escolhido. */
    static String lastBrowser(Context c) {
        return prefs(c).getString("last_browser", "");
    }

    static void setLastBrowser(Context c, String pkg) {
        prefs(c).edit().putString("last_browser", pkg == null ? "" : pkg).apply();
    }
}
