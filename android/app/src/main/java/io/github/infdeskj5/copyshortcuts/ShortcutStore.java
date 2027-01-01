package io.github.infdeskj5.copyshortcuts;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Guarda a lista de atalhos em SharedPreferences, como JSON. */
final class ShortcutStore {

    static final class Item {
        final String id;
        String name;
        String text;
        /** Pacote do navegador para "abrir no navegador"; vazio = navegador padrão do sistema. */
        String browser;

        Item(String id, String name, String text, String browser) {
            this.id = id;
            this.name = name;
            this.text = text;
            this.browser = browser == null ? "" : browser;
        }

        static Item create(String name, String text, String browser) {
            return new Item(UUID.randomUUID().toString(), name, text, browser);
        }
    }

    private static final String PREFS = "shortcuts";
    private static final String KEY = "items";

    private final SharedPreferences prefs;

    ShortcutStore(Context context) {
        prefs = context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    List<Item> load() {
        List<Item> items = new ArrayList<>();
        try {
            JSONArray array = new JSONArray(prefs.getString(KEY, "[]"));
            for (int i = 0; i < array.length(); i++) {
                JSONObject o = array.getJSONObject(i);
                items.add(new Item(o.getString("id"), o.getString("name"), o.getString("text"),
                        o.optString("browser", "")));
            }
        } catch (JSONException ignored) {
            // Dados corrompidos: começa com a lista vazia.
        }
        return items;
    }

    void save(List<Item> items) {
        JSONArray array = new JSONArray();
        try {
            for (Item it : items) {
                array.put(new JSONObject().put("id", it.id).put("name", it.name).put("text", it.text)
                        .put("browser", it.browser));
            }
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
        prefs.edit().putString(KEY, array.toString()).apply();
    }

    Item find(String id) {
        if (id == null) return null;
        for (Item it : load()) {
            if (it.id.equals(id)) return it;
        }
        return null;
    }
}
