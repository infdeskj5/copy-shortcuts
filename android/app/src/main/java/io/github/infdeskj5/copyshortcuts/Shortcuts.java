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
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.Icon;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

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

    /** Sufixo do id do atalho "abrir no navegador" (o de copiar usa o próprio id do item). */
    static final String OPEN_SUFFIX = "#open";

    private static ShortcutInfo buildOpen(Context context, ShortcutStore.Item item) {
        Intent intent = new Intent(context, OpenActivity.class)
                .setAction(Intent.ACTION_VIEW)
                .putExtra(CopyActivity.EXTRA_ID, item.id)
                .putExtra(CopyActivity.EXTRA_NAME, item.name)
                .putExtra(CopyActivity.EXTRA_TEXT, item.text)
                .putExtra(OpenActivity.EXTRA_BROWSER, item.browser);
        return new ShortcutInfo.Builder(context, item.id + OPEN_SUFFIX)
                .setShortLabel(item.name)
                .setLongLabel(item.name + " (abrir)")
                .setIcon(icon(context, item, true))
                .setIntent(intent)
                .build();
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
                .setIcon(icon(context, item, false))
                .setIntent(intent)
                .build();
    }

    /**
     * Ícone adaptativo (108dp, conteúdo dentro do círculo seguro de 66dp): a miniatura do site
     * sobre fundo branco, ou a primeira letra do nome sobre a cor do atalho. Com openBadge, um
     * selo azul com o símbolo de "abrir em nova janela" no canto mostra que o ícone abre o navegador.
     */
    private static Icon icon(Context context, ShortcutStore.Item item, boolean openBadge) {
        float density = context.getResources().getDisplayMetrics().density;
        int size = Math.round(108 * density);
        float center = size / 2f;
        Bitmap bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bmp);

        Bitmap thumb = Thumbs.forText(context, item.text);
        if (thumb != null) {
            canvas.drawColor(Color.WHITE);
            float box = 46 * density;
            float scale = box / Math.max(thumb.getWidth(), thumb.getHeight());
            float w = thumb.getWidth() * scale, h = thumb.getHeight() * scale;
            canvas.drawBitmap(thumb, null, new RectF(center - w / 2, center - h / 2, center + w / 2, center + h / 2),
                    new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG));
        } else {
            canvas.drawColor(colorFor(item.name));
            String trimmed = item.name == null ? "" : item.name.trim();
            String letter = trimmed.isEmpty() ? "?"
                    : trimmed.substring(0, trimmed.offsetByCodePoints(0, 1)).toUpperCase();
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setColor(Color.WHITE);
            p.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
            p.setTextSize(40 * density);
            p.setTextAlign(Paint.Align.CENTER);
            Rect bounds = new Rect();
            p.getTextBounds(letter, 0, letter.length(), bounds);
            canvas.drawText(letter, center, center - bounds.exactCenterY(), p);
        }

        if (openBadge) {
            float bx = center + 16 * density, by = center + 16 * density, r = 10.5f * density;
            Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
            ring.setColor(Color.WHITE);
            canvas.drawCircle(bx, by, r + 1.5f * density, ring);
            Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
            fill.setColor(0xFF3B6FE0);
            canvas.drawCircle(bx, by, r, fill);
            Drawable glyph = context.getDrawable(R.drawable.ic_open_browser).mutate();
            glyph.setTint(Color.WHITE);
            int g = Math.round(6.5f * density);
            glyph.setBounds(Math.round(bx) - g, Math.round(by) - g, Math.round(bx) + g, Math.round(by) + g);
            glyph.draw(canvas);
        }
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

    /** Fixa na tela inicial um ícone que abre o link/texto do atalho no navegador escolhido. */
    static boolean pinOpen(Context context, ShortcutStore.Item item) {
        if (!canPin(context)) return false;
        return context.getSystemService(ShortcutManager.class).requestPinShortcut(buildOpen(context, item), null);
    }

    /**
     * Atualiza os atalhos já fixados (nome, ícone, texto) e publica os primeiros como atalhos
     * dinâmicos, que aparecem ao segurar o ícone do app.
     */
    static void sync(Context context, List<ShortcutStore.Item> items) {
        ShortcutManager sm = context.getSystemService(ShortcutManager.class);
        if (sm == null) return;
        try {
            int max = Math.min(4, sm.getMaxShortcutCountPerActivity());
            List<ShortcutInfo> dynamic = new ArrayList<>();
            for (int i = 0; i < Math.min(max, items.size()); i++) dynamic.add(build(context, items.get(i)));
            sm.setDynamicShortcuts(dynamic);

            // Só monta os ícones dos atalhos que estão fixados: cada um é um bitmap grande.
            Set<String> pinned = new HashSet<>();
            for (ShortcutInfo info : sm.getPinnedShortcuts()) pinned.add(info.getId());
            List<ShortcutInfo> update = new ArrayList<>();
            for (ShortcutStore.Item it : items) {
                if (pinned.contains(it.id)) update.add(build(context, it));
                if (pinned.contains(it.id + OPEN_SUFFIX)) update.add(buildOpen(context, it));
            }
            if (!update.isEmpty()) sm.updateShortcuts(update);
        } catch (RuntimeException ignored) {
            // Limite de taxa ou launcher sem suporte: os atalhos continuam funcionando pelo app.
        }
    }

    /** Desativa um atalho excluído que ainda esteja fixado na tela inicial. */
    static void disable(Context context, String id) {
        ShortcutManager sm = context.getSystemService(ShortcutManager.class);
        if (sm == null) return;
        try {
            sm.disableShortcuts(Arrays.asList(id, id + OPEN_SUFFIX), "Este atalho foi excluído");
        } catch (RuntimeException ignored) {
        }
    }
}
