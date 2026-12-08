// Reconstructed from S28 V8 DEX Smali; not original Java source. Research only.
package com.cryptomutant.live;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.util.Xml;
import org.xmlpull.v1.XmlPullParser;
import java.io.StringReader;
import java.text.SimpleDateFormat;
import java.util.Locale;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends Activity {
    private WebView webView;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final ExecutorService io = Executors.newFixedThreadPool(3);

    @SuppressLint("SetJavaScriptEnabled")
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().getDecorView().setSystemUiVisibility(
            View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION |
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION |
            View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
        webView = new WebView(this);
        webView.setBackgroundColor(0xff080c15);
        webView.getSettings().setJavaScriptEnabled(true);
        webView.getSettings().setDomStorageEnabled(true);
        webView.getSettings().setAllowFileAccess(true);
        webView.getSettings().setAllowContentAccess(false);
        webView.getSettings().setAllowFileAccessFromFileURLs(false);
        webView.getSettings().setAllowUniversalAccessFromFileURLs(false);
        webView.setWebChromeClient(new WebChromeClient());
        webView.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                if (!request.isForMainFrame()) return false;
                return !request.getUrl().toString().startsWith("file:///android_asset/");
            }
        });
        webView.addJavascriptInterface(new MarketBridge(), "Android");
        setContentView(webView);
        webView.loadUrl("file:///android_asset/index.html");
    }

    private boolean allowed(String raw) {
        try {
            URL u = new URL(raw);
            if ("http".equalsIgnoreCase(u.getProtocol()) && "127.0.0.1".equals(u.getHost())
                && u.getPort() == 8765 && "/v1/signals".equals(u.getPath())) return true;
            if (!"https".equalsIgnoreCase(u.getProtocol())) return false;
            String h = u.getHost().toLowerCase(Locale.US);
            String p = u.getPath();
            return ("api.gateio.ws".equals(h) && (
                    p.matches("/api/v4/spot/(order_book|tickers|trades)") ||
                    p.matches("/api/v4/spot/(candlesticks|currency_pairs)") ||
                    p.matches("/api/v4/spot/(order_book|tickers|trades)") ||
                    p.matches("/api/v4/futures/usdt/(candlesticks|contract(s|_stats))") ||
                    p.matches("/api/v4/futures/usdt/(funding_rate|liq_orders|order_book|tickers|trades)")))
                || ("api.coingecko.com".equals(h) && ("/api/v3/global".equals(p) || "/api/v3/coins/markets".equals(p)))
                || ("pro-api.coinmarketcap.com".equals(h) && "/public-api/v3/cryptocurrency/listings/latest".equals(p))
                || ("api.alternative.me".equals(h) && "/fng/".equals(p))
                || ("koinbulteni.com".equals(h) && "/feed".equals(p));
        } catch (Exception ex) { return false; }
    }

    private String fetch(String url) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
        try {
            conn.setRequestMethod("GET");
            conn.setRequestProperty("Accept", "application/json");
            conn.setRequestProperty("User-Agent", "CryptoMutantLive/2.6 (Android; market read-only)");
            conn.setConnectTimeout(7000);
            conn.setReadTimeout(8500);
            conn.setUseCaches(false);
            int code = conn.getResponseCode();
            if(code != 200) throw new Exception("HTTP " + code);
            try(BufferedInputStream stream = new BufferedInputStream(conn.getInputStream());
                ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                byte[] bytes = new byte[16384]; int n;
                while ((n = stream.read(bytes)) >= 0) {
                    out.write(bytes, 0, n);
                    if(out.size() > 10 * 1024 * 1024) throw new Exception("Yanıt çok büyük");
                }
                return out.toString("UTF-8");
            }
        } finally { conn.disconnect(); }
    }

    // S28 returns all sorted USDT rows; the old core set is constructed but not used.
    private String condenseAllTickers(String response) throws Exception {
        JSONArray arr = new JSONArray(response);
        ArrayList<JSONObject> rows = new ArrayList<>();
        JSONArray symbols = new JSONArray();
        for (int i = 0; i < arr.length(); i++) {
            JSONObject v = arr.optJSONObject(i);
            if (v == null) continue;
            String p = v.optString("currency_pair");
            if (!p.endsWith("_USDT")) continue;
            symbols.put(p);
            rows.add(v);
        }
        Collections.sort(rows, new Comparator<JSONObject>() {
            @Override public int compare(JSONObject a, JSONObject b) {
                return Double.compare(b.optDouble("quote_volume", 0), a.optDouble("quote_volume", 0));
            }
        });
        Set<String> core = new HashSet<>();
        for(String t : new String[]{"BTC","ETH","BNB","SOL","XRP","NIL","AKE","PRCL","C98","MANTA","ADA","DOGE"}) core.add(t+"_USDT");
        JSONArray quotes = new JSONArray();
        for (int i=0;i<rows.size();i++) {
            JSONObject q = rows.get(i);
            quotes.put(q);
        }
        JSONObject result = new JSONObject();
        result.put("symbols",symbols);
        result.put("tickers",quotes);
        return result.toString();
    }

    private String parseNewsRss(String response) throws Exception {
        XmlPullParser parser = Xml.newPullParser();
        parser.setInput(new StringReader(response));
        JSONArray articles = new JSONArray();
        int depth = -1;
        String active = null, title = "", link = "", pub = "";
        StringBuilder value = new StringBuilder();
        int event;
        while ((event = parser.next()) != XmlPullParser.END_DOCUMENT && articles.length() < 18) {
            if (event == XmlPullParser.START_TAG) {
                String tag = parser.getName();
                if ("item".equalsIgnoreCase(tag) && depth < 0) {
                    depth = parser.getDepth(); title = ""; link = ""; pub = "";
                } else if (depth >= 0 && parser.getDepth() == depth + 1 &&
                    ("title".equals(tag) || "link".equals(tag) || "pubDate".equals(tag))) {
                    active = tag; value.setLength(0);
                }
            } else if ((event == XmlPullParser.TEXT || event == XmlPullParser.CDSECT) && active != null) {
                if (value.length() < 500) value.append(parser.getText());
            } else if (event == XmlPullParser.END_TAG) {
                String tag = parser.getName();
                if (active != null && active.equals(tag) && parser.getDepth() == depth + 1) {
                    String data = value.toString().trim();
                    if ("title".equals(tag)) title = data;
                    if ("link".equals(tag)) link = data;
                    if ("pubDate".equals(tag)) pub = data;
                    active = null;
                }
                if ("item".equalsIgnoreCase(tag) && depth == parser.getDepth()) {
                    if (!title.isEmpty() && link.startsWith("https://koinbulteni.com/")) {
                        JSONObject article = new JSONObject();
                        article.put("title", title.length() > 180 ? title.substring(0,180) : title);
                        article.put("link", link);
                        article.put("source", "Koin Bülteni");
                        long timestamp = 0;
                        try { timestamp = new SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss Z", Locale.ENGLISH).parse(pub).getTime()/1000; }
                        catch (Exception ignored) {}
                        article.put("ts",timestamp); articles.put(article);
                    }
                    depth = -1; active = null;
                }
            }
        }
        return articles.toString();
    }

    private class MarketBridge {
        @JavascriptInterface public void openNews(String address) {
            if (address == null || !address.startsWith("https://koinbulteni.com/")) return;
            mainHandler.post(() -> {
                try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(address))); }
                catch (Exception ignored) {}
            });
        }

        @JavascriptInterface public void get(String token, String url) {
            if (token==null || !token.matches("r[0-9]{1,9}") || !allowed(url)) return;
            io.execute(() -> {
                String result;
                try {
                    result=fetch(url);
                    if(url.equals("https://api.gateio.ws/api/v4/spot/tickers")) result=condenseAllTickers(result);
                    if(url.equals("https://koinbulteni.com/feed")) result=parseNewsRss(result);
                } catch(Exception ex) {
                    try {JSONObject e=new JSONObject();e.put("__error",ex.getMessage());result=e.toString();}
                    catch(Exception ignored){result="{\"__error\":\"Connection failed\"}";}
                }
                final String payload=result;
                mainHandler.post(() -> {
                    if(webView!=null) webView.evaluateJavascript(
                        "window.nativeResponse("+JSONObject.quote(token)+","+JSONObject.quote(payload)+")",null);
                });
            });
        }
    }

    @Override protected void onPause() { if(webView!=null)webView.onPause();super.onPause(); }
    @Override protected void onResume() { super.onResume();if(webView!=null)webView.onResume(); }
    @Override protected void onDestroy() {
        io.shutdownNow();
        if(webView!=null){webView.removeJavascriptInterface("Android");webView.destroy();webView=null;}
        super.onDestroy();
    }
}
