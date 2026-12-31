package io.github.infdeskj5.copyshortcuts;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Bundle;
import android.text.InputType;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.Menu;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.List;

public class MainActivity extends Activity {

    private static final int MENU_COPY = 1, MENU_EDIT = 2, MENU_PIN = 3,
            MENU_UP = 4, MENU_DOWN = 5, MENU_DELETE = 6;

    private ShortcutStore store;
    private List<ShortcutStore.Item> items;
    private LinearLayout list;
    private TextView empty;
    private boolean night;

    private int bg, card, textMain, textDim;

    @Override
    protected void attachBaseContext(Context base) {
        super.attachBaseContext(base);
        // Android 8 a 12: força claro/escuro antes de o tema e os recursos serem carregados.
        Configuration override = ThemePref.overrideFor(base);
        if (override != null) applyOverrideConfiguration(override);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        store = new ShortcutStore(this);
        night = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
        // Mesmas cores do tema (values/ e values-night/colors.xml): a janela que o sistema
        // mostra antes do layout tem exatamente a cor de fundo da tela, sem flash.
        bg = getColor(R.color.bg);
        card = getColor(R.color.card);
        textMain = getColor(R.color.text_main);
        textDim = getColor(R.color.text_dim);
        setContentView(buildLayout());
    }

    @Override
    protected void onResume() {
        super.onResume();
        items = store.load();
        render();
        Shortcuts.sync(this, items);
    }

    // ---------- layout ----------

    private int dp(float v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics()));
    }

    private View buildLayout() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(bg);
        root.setFitsSystemWindows(true); // respeita barra de status/navegação (inclusive edge-to-edge)

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(20), dp(16), dp(20), dp(8));

        TextView title = new TextView(this);
        title.setText(R.string.app_name);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 24);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextColor(textMain);
        header.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));

        // Barra inferior (ao alcance do polegar): tema + criar atalho.
        LinearLayout bottom = new LinearLayout(this);
        bottom.setOrientation(LinearLayout.HORIZONTAL);
        bottom.setGravity(Gravity.CENTER_VERTICAL);
        bottom.setPadding(dp(16), dp(8), dp(16), dp(12));

        Button add = new Button(this);
        add.setText("+ Novo atalho");
        add.setAllCaps(false);
        add.setTextColor(Color.WHITE);
        add.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        add.setTypeface(Typeface.DEFAULT_BOLD);
        add.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33FFFFFF),
                rounded(0xFF3B6FE0, dp(24)), null));
        add.setPadding(dp(18), 0, dp(18), 0);
        add.setMinHeight(dp(48));
        add.setMinimumHeight(dp(48));
        add.setStateListAnimator(null);
        add.setOnClickListener(v -> showEditor(null));

        ImageButton theme = new ImageButton(this);
        theme.setImageResource(R.drawable.ic_theme);
        theme.setImageTintList(ColorStateList.valueOf(textDim));
        TypedValue borderless = new TypedValue();
        getTheme().resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, borderless, true);
        theme.setBackgroundResource(borderless.resourceId);
        theme.setContentDescription("Tema");
        theme.setOnClickListener(v -> chooseTheme());
        LinearLayout.LayoutParams themeLp = new LinearLayout.LayoutParams(dp(48), dp(48));
        themeLp.setMarginEnd(dp(10));
        bottom.addView(theme, themeLp);
        bottom.addView(add, new LinearLayout.LayoutParams(0, dp(48), 1));

        TextView hint = new TextView(this);
        hint.setText("Toque para copiar • segure (ou ⋮) para editar e fixar na tela inicial");
        hint.setTextColor(textDim);
        hint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        hint.setPadding(dp(20), 0, dp(20), dp(8));

        ScrollView scroll = new ScrollView(this);
        scroll.setClipToPadding(false);
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(dp(12), dp(4), dp(12), dp(24));
        scroll.addView(list);

        empty = new TextView(this);
        empty.setText("Nenhum atalho ainda.\nToque em “+ Novo atalho” para criar o primeiro.");
        empty.setGravity(Gravity.CENTER);
        empty.setTextColor(textDim);
        empty.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        empty.setPadding(dp(24), dp(48), dp(24), dp(24));

        root.addView(header);
        root.addView(hint);
        root.addView(empty);
        root.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        root.addView(bottom);
        return root;
    }

    private GradientDrawable rounded(int color, int radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(radius);
        return d;
    }

    private void render() {
        list.removeAllViews();
        empty.setVisibility(items.isEmpty() ? View.VISIBLE : View.GONE);
        for (ShortcutStore.Item item : items) list.addView(row(item));
    }

    private View row(ShortcutStore.Item item) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(12), dp(10), dp(4), dp(10));
        GradientDrawable shape = rounded(card, dp(14));
        GradientDrawable mask = rounded(Color.WHITE, dp(14));
        row.setBackground(new RippleDrawable(ColorStateList.valueOf(0x22000000 | (night ? 0xFFFFFF : 0)), shape, mask));
        row.setElevation(night ? 0 : dp(1));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(dp(4), dp(5), dp(4), dp(5));
        row.setLayoutParams(lp);

        // "Avatar" com a mesma cor/letra do ícone do atalho
        TextView badge = new TextView(this);
        String trimmed = item.name.trim();
        badge.setText(trimmed.isEmpty() ? "?" : trimmed.substring(0, trimmed.offsetByCodePoints(0, 1)).toUpperCase());
        badge.setGravity(Gravity.CENTER);
        badge.setTextColor(Color.WHITE);
        badge.setTypeface(Typeface.DEFAULT_BOLD);
        badge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        badge.setBackground(rounded(Shortcuts.colorFor(item.name), dp(12)));
        row.addView(badge, new LinearLayout.LayoutParams(dp(44), dp(44)));

        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setPadding(dp(14), 0, dp(8), 0);
        TextView name = new TextView(this);
        name.setText(item.name);
        name.setTextColor(textMain);
        name.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
        name.setTypeface(Typeface.DEFAULT_BOLD);
        name.setSingleLine(true);
        name.setEllipsize(TextUtils.TruncateAt.END);
        TextView preview = new TextView(this);
        preview.setText(item.text.replace('\n', ' '));
        preview.setTextColor(textDim);
        preview.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        preview.setSingleLine(true);
        preview.setEllipsize(TextUtils.TruncateAt.END);
        texts.addView(name);
        texts.addView(preview);
        row.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));

        TextView more = new TextView(this);
        more.setText("⋮");
        more.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22);
        more.setTextColor(textDim);
        more.setGravity(Gravity.CENTER);
        TypedValue tv = new TypedValue();
        getTheme().resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, tv, true);
        more.setBackgroundResource(tv.resourceId);
        more.setContentDescription("Opções");
        more.setOnClickListener(v -> showMenu(v, item));
        row.addView(more, new LinearLayout.LayoutParams(dp(44), dp(44)));

        row.setOnClickListener(v -> Shortcuts.copy(this, item.name, item.text));
        row.setOnLongClickListener(v -> {
            showMenu(more, item);
            return true;
        });
        return row;
    }

    // ---------- ações ----------

    private void showMenu(View anchor, ShortcutStore.Item item) {
        PopupMenu popup = new PopupMenu(this, anchor);
        Menu m = popup.getMenu();
        m.add(0, MENU_COPY, 0, "Copiar");
        m.add(0, MENU_EDIT, 1, "Editar");
        m.add(0, MENU_PIN, 2, "Adicionar à tela inicial");
        int index = items.indexOf(item);
        if (index > 0) m.add(0, MENU_UP, 3, "Mover para cima");
        if (index < items.size() - 1) m.add(0, MENU_DOWN, 4, "Mover para baixo");
        m.add(0, MENU_DELETE, 5, "Excluir");
        popup.setOnMenuItemClickListener(mi -> {
            switch (mi.getItemId()) {
                case MENU_COPY: Shortcuts.copy(this, item.name, item.text); break;
                case MENU_EDIT: showEditor(item); break;
                case MENU_PIN: pin(item); break;
                case MENU_UP: move(item, -1); break;
                case MENU_DOWN: move(item, 1); break;
                case MENU_DELETE: confirmDelete(item); break;
            }
            return true;
        });
        popup.show();
    }

    private void chooseTheme() {
        new AlertDialog.Builder(this)
                .setTitle("Tema")
                .setSingleChoiceItems(ThemePref.LABELS, ThemePref.get(this), (d, which) -> {
                    d.dismiss();
                    ThemePref.set(this, which);
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    private void pin(ShortcutStore.Item item) {
        if (!Shortcuts.pin(this, item)) {
            Toast.makeText(this, "O launcher não permite fixar atalhos", Toast.LENGTH_LONG).show();
        }
    }

    private void move(ShortcutStore.Item item, int delta) {
        int i = items.indexOf(item), j = i + delta;
        if (i < 0 || j < 0 || j >= items.size()) return;
        items.set(i, items.get(j));
        items.set(j, item);
        commit();
    }

    private void confirmDelete(ShortcutStore.Item item) {
        new AlertDialog.Builder(this)
                .setTitle("Excluir “" + item.name + "”?")
                .setMessage("Se ele estiver na tela inicial, o ícone deixará de funcionar.")
                .setNegativeButton("Cancelar", null)
                .setPositiveButton("Excluir", (d, w) -> {
                    items.remove(item);
                    Shortcuts.disable(this, item.id);
                    commit();
                })
                .show();
    }

    private void commit() {
        store.save(items);
        render();
        Shortcuts.sync(this, items);
    }

    private void showEditor(ShortcutStore.Item existing) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(22), dp(8), dp(22), 0);

        EditText name = new EditText(this);
        name.setHint("Nome (aparece no ícone)");
        name.setSingleLine(true);
        name.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);

        EditText text = new EditText(this);
        text.setHint("Texto que será copiado");
        text.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        text.setMaxLines(8);
        text.setGravity(Gravity.TOP | Gravity.START);

        if (existing != null) {
            name.setText(existing.name);
            text.setText(existing.text);
        }
        box.addView(name);
        box.addView(text);

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(existing == null ? "Novo atalho" : "Editar atalho")
                .setView(box)
                .setNegativeButton("Cancelar", null)
                .setPositiveButton("Salvar", null)
                .create();
        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String n = name.getText().toString().trim();
            String t = text.getText().toString();
            if (n.isEmpty()) { name.setError("Dê um nome"); return; }
            if (t.isEmpty()) { text.setError("Digite o texto"); return; }
            if (existing == null) {
                items.add(ShortcutStore.Item.create(n, t));
            } else {
                existing.name = n;
                existing.text = t;
            }
            commit();
            dialog.dismiss();
        }));
        dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
        dialog.show();
        name.requestFocus();
    }
}
