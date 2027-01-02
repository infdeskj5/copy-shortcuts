package io.github.infdeskj5.copyshortcuts;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.net.Uri;
import android.util.Patterns;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/** Navegadores instalados e "abrir no navegador". */
final class Browsers {

    static final class Browser {
        /** Pacote; vazio = navegador padrão do sistema. */
        final String pkg;
        final String label;

        Browser(String pkg, String label) {
            this.pkg = pkg;
            this.label = label;
        }
    }

    private static final Pattern HAS_SCHEME = Pattern.compile("^[a-zA-Z][a-zA-Z0-9+.-]*://.*", Pattern.DOTALL);

    private Browsers() {}

    private static Intent webIntent(Uri uri) {
        return new Intent(Intent.ACTION_VIEW, uri).addCategory(Intent.CATEGORY_BROWSABLE);
    }

    /** Primeiro item: o padrão do sistema. Depois os navegadores instalados, em ordem alfabética. */
    static List<Browser> list(Context c) {
        PackageManager pm = c.getPackageManager();
        Intent probe = webIntent(Uri.parse("https://example.com"));

        Map<String, String> found = new LinkedHashMap<>();
        for (ResolveInfo ri : pm.queryIntentActivities(probe, PackageManager.MATCH_ALL)) {
            String pkg = ri.activityInfo.packageName;
            if (!found.containsKey(pkg)) found.put(pkg, ri.loadLabel(pm).toString());
        }
        List<Browser> browsers = new ArrayList<>();
        for (Map.Entry<String, String> e : found.entrySet()) browsers.add(new Browser(e.getKey(), e.getValue()));
        Collections.sort(browsers, (a, b) -> a.label.compareToIgnoreCase(b.label));

        String defaultLabel = "Navegador padrão do sistema";
        ResolveInfo def = pm.resolveActivity(probe, PackageManager.MATCH_DEFAULT_ONLY);
        if (def != null && found.containsKey(def.activityInfo.packageName)) {
            defaultLabel += " (" + found.get(def.activityInfo.packageName) + ")";
        }
        browsers.add(0, new Browser("", defaultLabel));
        return browsers;
    }

    /** O texto como link (http/https), ou null se ele não for um link. */
    static Uri linkUri(String text) {
        String t = text.trim();
        if (t.isEmpty() || t.contains(" ") || t.contains("\n")) return null;
        if (HAS_SCHEME.matcher(t).matches()) {
            Uri u = Uri.parse(t);
            String scheme = u.getScheme() == null ? "" : u.getScheme().toLowerCase();
            return scheme.equals("http") || scheme.equals("https") ? u : null;
        }
        return Patterns.WEB_URL.matcher(t).matches() ? Uri.parse("https://" + t) : null;
    }

    /** O texto do atalho como endereço; se não parecer um link, vira uma pesquisa na web. */
    static Uri toUri(String text) {
        String t = text.trim();
        Uri link = linkUri(t);
        if (link != null) return link;
        if (HAS_SCHEME.matcher(t).matches() && !t.contains(" ")) return Uri.parse(t); // outros esquemas (ftp://...)
        return Uri.parse("https://www.google.com/search?q=" + Uri.encode(t));
    }

    static void open(Activity activity, ShortcutStore.Item item) {
        Intent intent = webIntent(toUri(item.text));
        if (!item.browser.isEmpty()) {
            Intent specific = new Intent(intent).setPackage(item.browser);
            if (!activity.getPackageManager().queryIntentActivities(specific, 0).isEmpty()) {
                intent = specific;
            } else {
                Toast.makeText(activity.getApplicationContext(), "O navegador escolhido não está instalado; usando o padrão",
                        Toast.LENGTH_SHORT).show();
            }
        }
        try {
            activity.startActivity(intent);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(activity.getApplicationContext(), "Nenhum navegador encontrado", Toast.LENGTH_SHORT).show();
        }
    }
}
