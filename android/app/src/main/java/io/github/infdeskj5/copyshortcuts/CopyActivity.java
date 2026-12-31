package io.github.infdeskj5.copyshortcuts;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.widget.Toast;

/**
 * Destino dos atalhos fixados na tela inicial. Usa o tema Theme.NoDisplay, então não aparece
 * nenhuma tela: copia o texto e fecha na hora.
 */
public class CopyActivity extends Activity {

    static final String EXTRA_ID = "shortcut_id";
    static final String EXTRA_NAME = "shortcut_name";
    static final String EXTRA_TEXT = "shortcut_text";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Intent intent = getIntent();
        ShortcutStore.Item item = new ShortcutStore(this).find(intent.getStringExtra(EXTRA_ID));

        // O texto salvo no app é o que vale; o que vai no próprio atalho é só reserva.
        String name = item != null ? item.name : intent.getStringExtra(EXTRA_NAME);
        String text = item != null ? item.text : intent.getStringExtra(EXTRA_TEXT);

        if (text == null) {
            Toast.makeText(getApplicationContext(), "Este atalho não existe mais", Toast.LENGTH_SHORT).show();
        } else {
            Shortcuts.copy(this, name, text);
        }
        finish();
    }
}
