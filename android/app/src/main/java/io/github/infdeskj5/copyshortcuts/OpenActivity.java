package io.github.infdeskj5.copyshortcuts;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.widget.Toast;

/**
 * Destino dos ícones "abrir no navegador" da tela inicial. Sem interface (Theme.NoDisplay):
 * abre o link/texto do atalho no navegador escolhido para ele e fecha.
 */
public class OpenActivity extends Activity {

    static final String EXTRA_BROWSER = "shortcut_browser";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Intent intent = getIntent();
        String id = intent.getStringExtra(CopyActivity.EXTRA_ID);
        ShortcutStore.Item item = new ShortcutStore(this).find(id);
        if (item == null && intent.getStringExtra(CopyActivity.EXTRA_TEXT) != null) {
            // O que vai no próprio atalho é só reserva; o que está salvo no app é o que vale.
            item = new ShortcutStore.Item(id, intent.getStringExtra(CopyActivity.EXTRA_NAME),
                    intent.getStringExtra(CopyActivity.EXTRA_TEXT), intent.getStringExtra(EXTRA_BROWSER));
        }
        if (item == null) {
            Toast.makeText(getApplicationContext(), "Este atalho não existe mais", Toast.LENGTH_SHORT).show();
        } else {
            Browsers.open(this, item);
        }
        finish();
    }
}
