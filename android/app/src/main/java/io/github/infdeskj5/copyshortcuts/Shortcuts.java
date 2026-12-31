package io.github.infdeskj5.copyshortcuts;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ShortcutInfo;
import android.content.pm.ShortcutManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.Icon;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Área de transferência e atalhos do launcher (ShortcutManager). */
final class Shortcuts {

    private Shortcuts() {}

    /** Mesma paleta e mesmo hash do app de Windows. */
    private static final int[] COLORS = {
            0xFF3B6FE0, 0xFF00897B, 0xFF8E44AD, 0xFFD35400,
            0xFF2E7D32, 0xFFC2185B, 0xFF455A64, 0xFF1565C0
    };

    static int colorFor(String name) {
        int h = name == null ? 0 : name.hashCode();
        return COLORS[(h % COLORS.length + COLORS.length) % COLORS.length];
    }

    static void copy(Context context, String name, String text) {
        ClipboardManager cm = context.getSystemService(ClipboardManager.class);
        cm.setPrimaryClip(ClipData.newPlainText(name, text));
        Toast.makeText(context.getApplicationContext(), "“" + name + "” copiado", Toast.LENGTH_SHORT).show();
    }

    private static ShortcutInfo build(Context context, ShortcutStore.Item item) {
        Intent intent = new Intent(context, CopyActivity.class)
                .setAction(Intent.ACTION_VIEW)
                .putExtra(CopyActivity.EXTRA_ID, item.id)
                .putExtra(CopyActivity.EXTRA_NAME, item.name)
                .putExtra(CopyActivity.EXTRA_TEXT, item.text);
        return new ShortcutInfo.Builder(context, item.id)
                .setShortLabel(item.name)
                .setLongLabel(item.name)
                .setIcon(icon(context, item.name))
                .setIntent(intent)
                .build();
    }

    /** Ícone adaptativo: fundo colorido com a primeira letra do nome. */
    private static Icon icon(Context context, String name) {
        float density = context.getResources().getDisplayMetrics().density;
        int size = Math.round(108 * density);
        Bitmap bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bmp);
        canvas.drawColor(colorFor(name));

        String trimmed = name == null ? "" : name.trim();
        String letter = trimmed.isEmpty() ? "?"
                : trimmed.substring(0, trimmed.offsetByCodePoints(0, 1)).toUpperCase();
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(Color.WHITE);
        p.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        p.setTextSize(40 * density);
        p.setTextAlign(Paint.Align.CENTER);
        Rect bounds = new Rect();
        p.getTextBounds(letter, 0, letter.length(), bounds);
        canvas.drawText(letter, size / 2f, size / 2f - bounds.exactCenterY(), p);
        return Icon.createWithAdaptiveBitmap(bmp);
    }

    static boolean canPin(Context context) {
        ShortcutManager sm = context.getSystemService(ShortcutManager.class);
        return sm != null && sm.isRequestPinShortcutSupported();
    }

    static boolean pin(Context context, ShortcutStore.Item item) {
        if (!canPin(context)) return false;
        return context.getSystemService(ShortcutManager.class).requestPinShortcut(build(context, item), null);
    }

    /**
     * Atualiza os atalhos já fixados (nome, ícone, texto) e publica os primeiros como atalhos
     * dinâmicos, que aparecem ao segurar o ícone do app.
     */
    static void sync(Context context, List<ShortcutStore.Item> items) {
        ShortcutManager sm = context.getSystemService(ShortcutManager.class);
        if (sm == null) return;
        try {
            List<ShortcutInfo> all = new ArrayList<>();
            for (ShortcutStore.Item it : items) all.add(build(context, it));
            int max = Math.min(4, sm.getMaxShortcutCountPerActivity());
            sm.setDynamicShortcuts(new ArrayList<>(all.subList(0, Math.min(max, all.size()))));
            sm.updateShortcuts(all);
        } catch (RuntimeException ignored) {
            // Limite de taxa ou launcher sem suporte: os atalhos continuam funcionando pelo app.
        }
    }

    /** Desativa um atalho excluído que ainda esteja fixado na tela inicial. */
    static void disable(Context context, String id) {
        ShortcutManager sm = context.getSystemService(ShortcutManager.class);
        if (sm == null) return;
        try {
            sm.disableShortcuts(Collections.singletonList(id), "Este atalho foi excluído");
        } catch (RuntimeException ignored) {
        }
    }
}
