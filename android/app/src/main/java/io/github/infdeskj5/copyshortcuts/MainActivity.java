package io.github.infdeskj5.copyshortcuts;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Bitmap;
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
import android.widget.EditText;
import android.widget.ArrayAdapter;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.ScrollView;
import android.widget.Space;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import java.util.List;

public class MainActivity extends Activity {

    private static final int MENU_COPY = 1, MENU_EDIT = 2, MENU_PIN = 3, MENU_PIN_OPEN = 7,
            MENU_UP = 4, MENU_DOWN = 5, MENU_DELETE = 6;

    /** Tamanho do nome no bloco, por número de atalhos por linha (índice = colunas). */
    private static final int[] TILE_TEXT_SP = {0, 18, 16, 14, 13, 12, 11};

    private ShortcutStore store;
    private List<ShortcutStore.Item> items;
    private ScrollView scroll;
    private LinearLayout list;
    private TextView empty;
    private ImageButton alignButton;
    private boolean night;

    private int bg, card, textMain, textDim, accent, stroke;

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
        accent = getColor(R.color.accent);
        stroke = night ? 0xFF2C2F3A : 0xFFE0E2EA;
        setContentView(buildLayout());
    }

    @Override
    protected void onResume() {
        super.onResume();
        items = store.load();
        Thumbs.prune(this, items);
        render();
        Shortcuts.sync(this, items);
        fetchThumbnails();
    }

    /** Baixa as miniaturas que faltam; cada uma que chega atualiza a grade e os ícones fixados. */
    private void fetchThumbnails() {
        Context app = getApplicationContext();
        Thumbs.fetchMissing(this, items, () -> {
            List<ShortcutStore.Item> current = store.load();
            Thumbs.prune(app, current); // um atalho pode ter sido excluído durante o download
            if (!isDestroyed()) {
                items = current;
                render();
            }
            Shortcuts.sync(app, current);
        });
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

        // Barra inferior (ao alcance do polegar):
        // [atalhos por linha] [atalhos no fundo] [tema] ............ [+]
        LinearLayout bottom = new LinearLayout(this);
        bottom.setOrientation(LinearLayout.HORIZONTAL);
        bottom.setGravity(Gravity.CENTER_VERTICAL);
        bottom.setPadding(dp(12), dp(8), dp(16), dp(12));

        ImageButton columns = iconButton(R.drawable.ic_grid, "Atalhos por linha");
        columns.setOnClickListener(v -> chooseColumns());
        alignButton = iconButton(R.drawable.ic_arrow_up, "Atalhos no fundo da tela");
        alignButton.setOnClickListener(v -> {
            Settings.setBottomAligned(this, !Settings.bottomAligned(this));
            render();
        });
        ImageButton theme = iconButton(R.drawable.ic_theme, "Tema");
        theme.setOnClickListener(v -> chooseTheme());

        ImageButton add = new ImageButton(this);
        add.setImageResource(R.drawable.ic_add);
        add.setImageTintList(ColorStateList.valueOf(Color.WHITE));
        add.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33FFFFFF),
                rounded(0xFF3B6FE0, dp(16)), null));
        add.setContentDescription("Novo atalho");
        add.setOnClickListener(v -> showEditor(null));

        for (ImageButton b : new ImageButton[]{columns, alignButton, theme}) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(48), dp(48));
            lp.setMarginEnd(dp(4));
            bottom.addView(b, lp);
        }
        bottom.addView(new Space(this), new LinearLayout.LayoutParams(0, 1, 1));
        bottom.addView(add, new LinearLayout.LayoutParams(dp(56), dp(48)));

        TextView hint = new TextView(this);
        hint.setText("Toque para copiar • segure para editar, mover ou fixar na tela inicial");
        hint.setTextColor(textDim);
        hint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        hint.setPadding(dp(20), 0, dp(20), dp(8));

        scroll = new ScrollView(this);
        scroll.setClipToPadding(false);
        // fillViewport: a grade ocupa ao menos a altura visível, para poder ser alinhada embaixo.
        scroll.setFillViewport(true);
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(dp(12), dp(4), dp(12), dp(8));
        scroll.addView(list, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        empty = new TextView(this);
        empty.setText("Nenhum atalho ainda.\nToque em “+” para criar o primeiro.");
        empty.setGravity(Gravity.CENTER);
        empty.setTextColor(textDim);
        empty.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        empty.setPadding(dp(24), dp(48), dp(24), dp(48));

        root.addView(header);
        root.addView(hint);
        root.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        root.addView(bottom);
        return root;
    }

    private ImageButton iconButton(int icon, String description) {
        ImageButton b = new ImageButton(this);
        b.setImageResource(icon);
        b.setImageTintList(ColorStateList.valueOf(textDim));
        TypedValue borderless = new TypedValue();
        getTheme().resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, borderless, true);
        b.setBackgroundResource(borderless.resourceId);
        b.setContentDescription(description);
        return b;
    }

    private GradientDrawable rounded(int color, int radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(radius);
        return d;
    }

    private GradientDrawable outlined(int color, int radius) {
        GradientDrawable d = rounded(color, radius);
        d.setStroke(Math.max(1, dp(1)), stroke);
        return d;
    }

    private void render() {
        boolean bottomAligned = Settings.bottomAligned(this);
        // Botão "atalhos no fundo" destacado quando ativo.
        alignButton.setImageTintList(ColorStateList.valueOf(bottomAligned ? accent : textDim));
        if (bottomAligned) {
            alignButton.setBackground(new RippleDrawable(ColorStateList.valueOf(0x22000000 | (accent & 0xFFFFFF)),
                    rounded((accent & 0xFFFFFF) | 0x2E000000, dp(24)), null));
        } else {
            TypedValue borderless = new TypedValue();
            getTheme().resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, borderless, true);
            alignButton.setBackgroundResource(borderless.resourceId);
        }
        alignButton.setContentDescription(bottomAligned ? "Atalhos no topo da tela" : "Atalhos no fundo da tela");

        list.removeAllViews();
        list.setGravity(bottomAligned ? Gravity.BOTTOM : Gravity.TOP);
        if (items.isEmpty()) {
            list.addView(empty, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            return;
        }

        int cols = Settings.columns(this);
        int avail = getResources().getDisplayMetrics().widthPixels - list.getPaddingLeft() - list.getPaddingRight();
        int cellWidth = avail / cols - 2 * dp(4);
        // Quanto mais atalhos por linha, menor o bloco (e o texto).
        int tileHeight = Math.max(dp(52), Math.min(dp(96), Math.round(cellWidth * 0.72f)));

        LinearLayout row = null;
        for (int i = 0; i < items.size(); i++) {
            if (i % cols == 0) {
                row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                list.addView(row, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            }
            row.addView(cell(items.get(i), cols, tileHeight), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        }
        // Completa a última linha para os blocos manterem a mesma largura.
        for (int k = items.size() % cols; k != 0 && k < cols; k++) {
            row.addView(new Space(this), new LinearLayout.LayoutParams(0, 1, 1));
        }
        // No fundo da tela: começa mostrando a parte de baixo; rola para cima para ver o resto.
        if (bottomAligned) scroll.post(() -> scroll.scrollTo(0, list.getHeight()));
    }

    private View cell(ShortcutStore.Item item, int cols, int tileHeight) {
        int radius = cols >= 5 ? dp(10) : dp(14);
        boolean small = cols >= 5;

        LinearLayout cell = new LinearLayout(this);
        cell.setOrientation(LinearLayout.VERTICAL);
        cell.setPadding(dp(4), dp(4), dp(4), dp(6));

        Bitmap thumb = Thumbs.forText(this, item.text);

        LinearLayout tile = new LinearLayout(this);
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setGravity(Gravity.CENTER);
        tile.setPadding(dp(small ? 3 : 8), dp(4), dp(small ? 3 : 8), dp(4));
        tile.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33FFFFFF),
                rounded(Shortcuts.colorFor(item.name), radius), null));
        tile.setOnClickListener(v -> Shortcuts.copy(this, item.name, item.text));
        tile.setOnLongClickListener(v -> {
            showMenu(v, item);
            return true;
        });

        if (thumb != null) {
            // Miniatura do site num quadrado branco, para ícones com fundo transparente ficarem legíveis.
            ImageView image = new ImageView(this);
            image.setImageBitmap(thumb);
            image.setScaleType(ImageView.ScaleType.FIT_CENTER);
            int pad = dp(small ? 2 : 3);
            image.setPadding(pad, pad, pad, pad);
            image.setBackground(rounded(Color.WHITE, dp(small ? 5 : 8)));
            int side = Math.min(Math.round(tileHeight * 0.44f), dp(40));
            LinearLayout.LayoutParams imageLp = new LinearLayout.LayoutParams(side, side);
            imageLp.bottomMargin = dp(small ? 2 : 4);
            tile.addView(image, imageLp);
        }

        TextView name = new TextView(this);
        name.setText(item.name);
        name.setGravity(Gravity.CENTER);
        name.setTextColor(Color.WHITE);
        name.setTypeface(Typeface.DEFAULT_BOLD);
        name.setTextSize(TypedValue.COMPLEX_UNIT_SP, TILE_TEXT_SP[cols]);
        name.setMaxLines(thumb != null ? (cols <= 2 ? 2 : 1) : (cols <= 2 ? 2 : 3));
        name.setEllipsize(TextUtils.TruncateAt.END);
        tile.addView(name);
        cell.addView(tile, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, tileHeight));

        // Botão "abrir no navegador", logo abaixo do bloco.
        LinearLayout open = new LinearLayout(this);
        open.setOrientation(LinearLayout.HORIZONTAL);
        open.setGravity(Gravity.CENTER);
        open.setBackground(new RippleDrawable(ColorStateList.valueOf(0x22000000 | (night ? 0xFFFFFF : 0)),
                outlined(card, radius), null));
        open.setContentDescription("Abrir “" + item.name + "” no navegador");
        open.setOnClickListener(v -> Browsers.open(this, item));
        ImageView icon = new ImageView(this);
        icon.setImageResource(R.drawable.ic_open_browser);
        icon.setImageTintList(ColorStateList.valueOf(textDim));
        int iconSize = small ? dp(14) : dp(16);
        open.addView(icon, new LinearLayout.LayoutParams(iconSize, iconSize));
        if (cols <= 3) {
            TextView label = new TextView(this);
            label.setText("Abrir");
            label.setTextColor(textDim);
            label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            label.setPadding(dp(5), 0, 0, 0);
            open.addView(label);
        }
        LinearLayout.LayoutParams openLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, small ? dp(28) : dp(32));
        openLp.topMargin = dp(4);
        cell.addView(open, openLp);
        return cell;
    }

    // ---------- ações ----------

    private void showMenu(View anchor, ShortcutStore.Item item) {
        PopupMenu popup = new PopupMenu(this, anchor);
        Menu m = popup.getMenu();
        m.add(0, MENU_COPY, 0, "Copiar");
        m.add(0, MENU_EDIT, 1, "Editar");
        m.add(0, MENU_PIN, 2, "Tela inicial: copiar");
        m.add(0, MENU_PIN_OPEN, 2, "Tela inicial: abrir no navegador");
        int index = items.indexOf(item);
        if (index > 0) m.add(0, MENU_UP, 3, "Mover para trás");
        if (index < items.size() - 1) m.add(0, MENU_DOWN, 4, "Mover para frente");
        m.add(0, MENU_DELETE, 5, "Excluir");
        popup.setOnMenuItemClickListener(mi -> {
            switch (mi.getItemId()) {
                case MENU_COPY: Shortcuts.copy(this, item.name, item.text); break;
                case MENU_EDIT: showEditor(item); break;
                case MENU_PIN: pin(item); break;
                case MENU_PIN_OPEN: pinOpen(item); break;
                case MENU_UP: move(item, -1); break;
                case MENU_DOWN: move(item, 1); break;
                case MENU_DELETE: confirmDelete(item); break;
            }
            return true;
        });
        popup.show();
    }

    private void chooseColumns() {
        String[] labels = new String[Settings.MAX_COLUMNS];
        for (int n = 1; n <= Settings.MAX_COLUMNS; n++) {
            labels[n - 1] = n + (n == 1 ? " atalho por linha" : " atalhos por linha");
        }
        new AlertDialog.Builder(this)
                .setTitle("Atalhos por linha")
                .setSingleChoiceItems(labels, Settings.columns(this) - 1, (d, which) -> {
                    d.dismiss();
                    Settings.setColumns(this, which + 1);
                    render();
                })
                .setNegativeButton("Cancelar", null)
                .show();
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

    private void pinOpen(ShortcutStore.Item item) {
        if (!Shortcuts.pinOpen(this, item)) {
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
        Thumbs.prune(this, items); // sem atalhos de um site, a miniatura dele é apagada
        render();
        Shortcuts.sync(this, items);
        fetchThumbnails();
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

        // Navegador do botão "Abrir": no início o padrão do sistema, depois o último escolhido.
        TextView browserLabel = new TextView(this);
        browserLabel.setText("Abrir no navegador");
        browserLabel.setTextColor(textDim);
        browserLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        browserLabel.setPadding(dp(4), dp(14), 0, 0);
        List<Browsers.Browser> browsers = Browsers.list(this);
        String[] browserNames = new String[browsers.size()];
        for (int i = 0; i < browsers.size(); i++) browserNames[i] = browsers.get(i).label;
        Spinner browser = new Spinner(this);
        browser.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, browserNames));
        String selected = existing != null ? existing.browser : Settings.lastBrowser(this);
        for (int i = 0; i < browsers.size(); i++) {
            if (browsers.get(i).pkg.equals(selected)) browser.setSelection(i);
        }

        if (existing != null) {
            name.setText(existing.name);
            text.setText(existing.text);
        }
        box.addView(name);
        box.addView(text);
        box.addView(browserLabel);
        box.addView(browser);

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
            String pkg = browsers.get(browser.getSelectedItemPosition()).pkg;
            Settings.setLastBrowser(this, pkg);
            if (existing == null) {
                items.add(ShortcutStore.Item.create(n, t, pkg));
            } else {
                existing.name = n;
                existing.text = t;
                existing.browser = pkg;
            }
            commit();
            dialog.dismiss();
        }));
        dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
        dialog.show();
        name.requestFocus();
    }
}
