package io.github.infdeskj5.copyshortcuts;

import android.app.Activity;
import android.app.UiModeManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.os.Build;

/**
 * Tema escolhido no app: seguir o sistema, claro ou escuro.
 *
 * Android 13+: o modo vai para o sistema (UiModeManager.setApplicationNightMode). Assim ele
 * vale também para a janela de abertura, a splash e a miniatura em "recentes", que o sistema
 * desenha a partir do tema antes de o app rodar. É o que evita o flash claro ao abrir no escuro.
 *
 * Android 8 a 12: não há esse recurso, então a configuração da Activity é sobrescrita em
 * attachBaseContext. As telas do app respeitam a escolha; só a janela de abertura segue o sistema.
 */
final class ThemePref {

    static final int SYSTEM = 0, LIGHT = 1, DARK = 2;
    static final String[] LABELS = {"Seguir o sistema", "Claro", "Escuro"};

    private static final String PREFS = "settings";
    private static final String KEY = "theme";

    private ThemePref() {}

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    static int get(Context c) {
        int mode = prefs(c).getInt(KEY, SYSTEM);
        return mode == LIGHT || mode == DARK ? mode : SYSTEM;
    }

    static void set(Activity activity, int mode) {
        if (mode == get(activity)) return;
        prefs(activity).edit().putInt(KEY, mode).commit(); // commit: precisa estar salvo antes de recriar
        if (Build.VERSION.SDK_INT >= 33) {
            // O sistema troca a configuração e recria a Activity sozinho.
            activity.getSystemService(UiModeManager.class).setApplicationNightMode(
                    mode == DARK ? UiModeManager.MODE_NIGHT_YES
                            : mode == LIGHT ? UiModeManager.MODE_NIGHT_NO
                            : UiModeManager.MODE_NIGHT_AUTO);
        } else {
            activity.recreate();
        }
    }

    /**
     * Para Android 8 a 12: a configuração que a Activity deve aplicar sobre a do sistema,
     * ou null quando não há nada a forçar.
     */
    static Configuration overrideFor(Context base) {
        if (Build.VERSION.SDK_INT >= 33) return null;
        int mode = get(base);
        if (mode == SYSTEM) return null;
        Configuration c = new Configuration();
        int uiMode = base.getResources().getConfiguration().uiMode;
        c.uiMode = (uiMode & ~Configuration.UI_MODE_NIGHT_MASK)
                | (mode == DARK ? Configuration.UI_MODE_NIGHT_YES : Configuration.UI_MODE_NIGHT_NO);
        return c;
    }
}
