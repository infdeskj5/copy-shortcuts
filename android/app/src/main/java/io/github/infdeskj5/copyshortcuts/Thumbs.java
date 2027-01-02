package io.github.infdeskj5.copyshortcuts;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Miniaturas (ícone do site) dos atalhos que são links.
 *
 * Uma miniatura por site (host sem "www."), em files/thumbs/&lt;site&gt;.png. É baixada uma vez e
 * apagada quando nenhum atalho aponta mais para aquele site (prune).
 */
final class Thumbs {

    private static final int MAX_SIZE = 192;
    private static final String UA =
            "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Mobile Safari/537.36";

    private static final ExecutorService EXEC = Executors.newSingleThreadExecutor();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    // Acessados só na thread principal.
    private static final Set<String> inFlight = new HashSet<>();
    private static final Set<String> failed = new HashSet<>(); // nesta sessão, para não insistir
    private static final Map<String, Bitmap> cache = new HashMap<>();

    private static final Pattern LINK_TAG = Pattern.compile("<link\\b[^>]*>", Pattern.CASE_INSENSITIVE);
    private static final Pattern ATTR = Pattern.compile(
            "([a-zA-Z][a-zA-Z0-9_:-]*)\\s*=\\s*(\"([^\"]*)\"|'([^']*)'|([^\\s>]+))");
    private static final Pattern SIZE = Pattern.compile("(\\d+)\\s*[xX]\\s*(\\d+)");

    private Thumbs() {}

    /** Chave do site de um atalho (host sem "www."), ou null se o texto não é um link. */
    static String siteOf(String text) {
        Uri uri = Browsers.linkUri(text);
        String host = uri == null ? null : uri.getHost();
        if (host == null || host.isEmpty()) return null;
        host = host.toLowerCase(Locale.ROOT);
        if (host.startsWith("www.")) host = host.substring(4);
        return host.replaceAll("[^a-z0-9.-]", "_");
    }

    private static File dir(Context c) {
        return new File(c.getFilesDir(), "thumbs");
    }

    private static File file(Context c, String site) {
        return new File(dir(c), site + ".png");
    }

    /** Miniatura já baixada do site do texto, ou null. */
    static Bitmap forText(Context c, String text) {
        String site = siteOf(text);
        if (site == null) return null;
        Bitmap b = cache.get(site);
        if (b == null) {
            File f = file(c, site);
            if (f.exists()) {
                b = BitmapFactory.decodeFile(f.getPath());
                if (b != null) cache.put(site, b);
            }
        }
        return b;
    }

    /** Baixa, em segundo plano, as miniaturas que faltam. onNew roda na thread principal a cada uma baixada. */
    static void fetchMissing(Context context, List<ShortcutStore.Item> items, Runnable onNew) {
        Context app = context.getApplicationContext();
        for (ShortcutStore.Item item : items) {
            String site = siteOf(item.text);
            if (site == null || inFlight.contains(site) || failed.contains(site) || file(app, site).exists()) continue;
            String host = Browsers.linkUri(item.text).getHost();
            inFlight.add(site);
            EXEC.execute(() -> {
                boolean ok;
                try {
                    ok = download(app, site, host);
                } catch (Throwable t) {
                    ok = false;
                }
                boolean success = ok;
                MAIN.post(() -> {
                    inFlight.remove(site);
                    if (success) {
                        cache.remove(site);
                        onNew.run();
                    } else {
                        failed.add(site);
                    }
                });
            });
        }
    }

    /** Apaga as miniaturas de sites que nenhum atalho usa mais. */
    static void prune(Context c, List<ShortcutStore.Item> items) {
        Set<String> used = new HashSet<>();
        for (ShortcutStore.Item it : items) {
            String site = siteOf(it.text);
            if (site != null) used.add(site);
        }
        File[] files = dir(c).listFiles();
        if (files == null) return;
        for (File f : files) {
            String name = f.getName();
            String site = name.endsWith(".png") ? name.substring(0, name.length() - 4) : name;
            if (!used.contains(site)) {
                //noinspection ResultOfMethodCallIgnored
                f.delete();
                cache.remove(site);
                failed.remove(site);
            }
        }
    }

    // ---------- download ----------

    private static final class Candidate {
        final String url;
        final int score;

        Candidate(String url, int score) {
            this.url = url;
            this.score = Math.min(score, 512); // ícones enormes não valem mais que um de 512
        }
    }

    private static final class Response {
        byte[] body;
        String url;
        String type;
    }

    private static boolean download(Context c, String site, String host) throws Exception {
        List<Candidate> candidates = new ArrayList<>();
        String origin = "https://" + host;
        Response page = null;
        try {
            page = get(origin + "/", 512 * 1024);
        } catch (Exception ignored) {
            // Sem a página ainda dá para tentar o /favicon.ico.
        }
        if (page != null && page.body != null) {
            origin = originOf(page.url, origin);
            parseHtml(new String(page.body, StandardCharsets.UTF_8), page.url, candidates);
        }
        candidates.add(new Candidate(origin + "/favicon.ico", 16));
        candidates.sort((a, b) -> b.score - a.score);

        Set<String> tried = new HashSet<>();
        for (Candidate cand : candidates) {
            if (!tried.add(cand.url) || tried.size() > 6) continue;
            Bitmap bmp = fetchBitmap(cand.url);
            if (bmp != null && bmp.getWidth() >= 16 && bmp.getHeight() >= 16) {
                save(c, site, bmp);
                return true;
            }
        }
        return false;
    }

    private static String originOf(String url, String fallback) {
        try {
            URL u = new URL(url);
            return u.getProtocol() + "://" + u.getHost() + (u.getPort() > 0 ? ":" + u.getPort() : "");
        } catch (Exception e) {
            return fallback;
        }
    }

    private static void parseHtml(String html, String baseUrl, List<Candidate> out) {
        Matcher tag = LINK_TAG.matcher(html);
        while (tag.find()) {
            Map<String, String> a = attributes(tag.group());
            String rel = a.containsKey("rel") ? a.get("rel").toLowerCase(Locale.ROOT) : "";
            String href = a.get("href");
            if (href == null || href.isEmpty()) continue;
            String type = a.containsKey("type") ? a.get("type").toLowerCase(Locale.ROOT) : "";
            int size = largestSize(a.get("sizes"));

            if (rel.contains("manifest")) {
                try {
                    parseManifest(resolve(baseUrl, href), out);
                } catch (Exception ignored) {
                }
                continue;
            }
            boolean apple = rel.contains("apple-touch-icon");
            boolean icon = apple || (" " + rel + " ").matches(".*\\sicon\\s.*");
            if (!icon || rel.contains("mask-icon") || type.contains("svg") || isSvg(href)) continue;
            int score = size > 0 ? size : apple ? 180 : href.toLowerCase(Locale.ROOT).endsWith(".ico") ? 32 : 48;
            out.add(new Candidate(resolve(baseUrl, href), score));
        }
    }

    private static void parseManifest(String url, List<Candidate> out) throws Exception {
        Response r = get(url, 256 * 1024);
        if (r.body == null) return;
        JSONArray icons = new JSONObject(new String(r.body, StandardCharsets.UTF_8)).optJSONArray("icons");
        if (icons == null) return;
        for (int i = 0; i < icons.length(); i++) {
            JSONObject o = icons.optJSONObject(i);
            if (o == null) continue;
            String src = o.optString("src", "");
            String purpose = o.optString("purpose", "any");
            if (src.isEmpty() || isSvg(src) || o.optString("type", "").contains("svg")
                    || (purpose.contains("monochrome") && !purpose.contains("any"))) continue;
            int size = largestSize(o.optString("sizes", ""));
            out.add(new Candidate(resolve(r.url, src), (size > 0 ? size : 96) - (purpose.contains("any") ? 0 : 1)));
        }
    }

    private static boolean isSvg(String href) {
        String h = href.toLowerCase(Locale.ROOT);
        int q = h.indexOf('?');
        if (q >= 0) h = h.substring(0, q);
        return h.endsWith(".svg") || h.startsWith("data:image/svg");
    }

    private static Map<String, String> attributes(String tag) {
        Map<String, String> map = new HashMap<>();
        Matcher m = ATTR.matcher(tag);
        while (m.find()) {
            String v = m.group(3) != null ? m.group(3) : m.group(4) != null ? m.group(4) : m.group(5);
            map.put(m.group(1).toLowerCase(Locale.ROOT), v.replace("&amp;", "&").trim());
        }
        return map;
    }

    private static int largestSize(String sizes) {
        if (sizes == null) return 0;
        int best = 0;
        Matcher m = SIZE.matcher(sizes);
        while (m.find()) {
            try {
                best = Math.max(best, Math.min(Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2))));
            } catch (NumberFormatException ignored) {
            }
        }
        return best;
    }

    private static String resolve(String base, String href) {
        if (href.startsWith("data:")) return href;
        try {
            return new URL(new URL(base), href).toString();
        } catch (Exception e) {
            return href;
        }
    }

    private static Bitmap fetchBitmap(String url) {
        try {
            byte[] data;
            if (url.startsWith("data:")) {
                int comma = url.indexOf(',');
                if (comma < 0 || !url.substring(0, comma).contains(";base64")) return null;
                data = Base64.decode(url.substring(comma + 1), Base64.DEFAULT);
            } else {
                Response r = get(url, 1024 * 1024);
                data = r.body;
            }
            if (data == null) return null;
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(data, 0, data.length, bounds);
            if (bounds.outWidth <= 0) return null;
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = 1;
            while (Math.min(bounds.outWidth, bounds.outHeight) / (opts.inSampleSize * 2) >= MAX_SIZE) opts.inSampleSize *= 2;
            return BitmapFactory.decodeByteArray(data, 0, data.length, opts);
        } catch (Exception | OutOfMemoryError e) {
            return null;
        }
    }

    private static void save(Context c, String site, Bitmap bmp) throws Exception {
        int w = bmp.getWidth(), h = bmp.getHeight();
        float scale = Math.min(1f, MAX_SIZE / (float) Math.max(w, h));
        if (scale < 1f) bmp = Bitmap.createScaledBitmap(bmp, Math.round(w * scale), Math.round(h * scale), true);
        File d = dir(c);
        //noinspection ResultOfMethodCallIgnored
        d.mkdirs();
        File tmp = new File(d, site + ".tmp");
        try (OutputStream out = new FileOutputStream(tmp)) {
            bmp.compress(Bitmap.CompressFormat.PNG, 100, out);
        }
        if (!tmp.renameTo(file(c, site))) throw new IllegalStateException("rename");
    }

    /** GET seguindo até 5 redirecionamentos, lendo no máximo maxBytes. */
    private static Response get(String url, int maxBytes) throws Exception {
        for (int hop = 0; hop < 6; hop++) {
            HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
            conn.setInstanceFollowRedirects(false);
            conn.setConnectTimeout(8000);
            conn.setReadTimeout(8000);
            conn.setRequestProperty("User-Agent", UA);
            conn.setRequestProperty("Accept", "text/html,application/xhtml+xml,image/*,*/*;q=0.8");
            try {
                int code = conn.getResponseCode();
                if (code >= 300 && code < 400) {
                    String loc = conn.getHeaderField("Location");
                    if (loc == null) return new Response();
                    url = new URL(new URL(url), loc).toString();
                    continue;
                }
                Response r = new Response();
                r.url = url;
                r.type = conn.getContentType();
                if (code != 200) return r;
                try (InputStream in = conn.getInputStream()) {
                    ByteArrayOutputStream buf = new ByteArrayOutputStream();
                    byte[] chunk = new byte[16 * 1024];
                    int n;
                    while ((n = in.read(chunk)) > 0 && buf.size() < maxBytes) buf.write(chunk, 0, n);
                    r.body = buf.toByteArray();
                }
                return r;
            } finally {
                conn.disconnect();
            }
        }
        return new Response();
    }
}
