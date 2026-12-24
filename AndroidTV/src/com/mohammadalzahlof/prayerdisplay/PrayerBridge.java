package www.alzahlof.com;

import android.content.Context;
import android.content.Intent;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.NetworkInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.provider.Settings;
import android.util.Base64;
import android.util.Log;
import android.webkit.JavascriptInterface;
import android.webkit.WebView;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class PrayerBridge {
    private static final String SOURCE = "https://masjidbox.com/prayer-times/masjid-annur";
    private static final String BROWSER_USER_AGENT = "Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36";
    private static final String[] NAMES = {"Fajr","Shuruq","Dhuhr","Asr","Maghrib","Isha"};
    private final Context context;
    private final WebView web;
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private volatile long lastFetch;
    private volatile String cached = "{}";
    private volatile long lastWeatherFetch;
    private volatile String weather = "{\"place\":\"Christchurch\",\"temp\":\"—\",\"label\":\"Weather\"}";

    public PrayerBridge(Context context, WebView web) {
        this.context = context.getApplicationContext();
        this.web = web;
        cached = this.context.getSharedPreferences("prayer_display", Context.MODE_PRIVATE)
                .getString("prayer_cache", "{}");
        weather = this.context.getSharedPreferences("prayer_display", Context.MODE_PRIVATE)
                .getString("weather_cache", weather);
        AdhanScheduler.schedule(this.context);
    }

    @JavascriptInterface public String getPrayerTimes() {
        if (System.currentTimeMillis() - lastFetch > 900_000) refreshTimes();
        return cached;
    }

    @JavascriptInterface public void refreshTimes() {
        if (System.currentTimeMillis() - lastFetch < 900_000) return;
        lastFetch = System.currentTimeMillis();
        worker.execute(() -> {
            try {
                HttpURLConnection connection = (HttpURLConnection)new URL(SOURCE).openConnection();
                connection.setRequestProperty("User-Agent", BROWSER_USER_AGENT);
                connection.setRequestProperty("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8");
                connection.setRequestProperty("Accept-Language", "en-NZ,en;q=0.9");
                connection.setConnectTimeout(15000);
                connection.setReadTimeout(15000);
                int status = connection.getResponseCode();
                if (status != HttpURLConnection.HTTP_OK) throw new Exception("Masjidbox returned HTTP " + status);
                InputStream input = connection.getInputStream();
                ByteArrayOutputStream output = new ByteArrayOutputStream();
                byte[] buffer = new byte[8192]; int count;
                while ((count = input.read(buffer)) > 0 && output.size() < 1_000_000) output.write(buffer, 0, count);
                input.close(); connection.disconnect();
                String html = new String(output.toByteArray(), StandardCharsets.UTF_8);
                JSONObject result = new JSONObject();
                for (String name : NAMES) {
                    Matcher label = Pattern.compile("(?is)<span[^>]*>\\s*" + name + "\\s*</span>").matcher(html);
                    if (!label.find()) continue;
                    int start = html.lastIndexOf("<li", label.start());
                    int end = html.indexOf("</li>", label.end());
                    if (start < 0 || end < 0) continue;
                    String item = html.substring(start, end);
                    Matcher date = Pattern.compile("(?i)dateTime=\"[^\"]*T(\\d{2}):(\\d{2}):\\d{2}[^\"]*\"").matcher(item);
                    if (!date.find()) continue;
                    int hour24 = Integer.parseInt(date.group(1));
                    String half = hour24 < 12 ? "AM" : "PM";
                    int hour12 = hour24 % 12; if (hour12 == 0) hour12 = 12;
                    result.put(name, String.format(Locale.US, "%d:%s %s", hour12, date.group(2), half));
                }
                if (result.length() >= 5) {
                    cached = result.toString();
                    context.getSharedPreferences("prayer_display", Context.MODE_PRIVATE).edit()
                            .putString("prayer_cache", cached).apply();
                    AdhanScheduler.schedule(context);
                    String payload = JSONObject.quote(cached);
                    if (web != null) web.post(() -> web.evaluateJavascript(
                            "window.onPrayerData && window.onPrayerData(" + payload + ")", null));
                }
            } catch (Exception error) {
                Log.w("PrayerBridge", "Masjidbox prayer refresh failed: " + error.getMessage());
            }
        });
    }

    @JavascriptInterface public boolean savePrayerSettings(String raw) {
        try {
            JSONObject settings = new JSONObject(raw);
            context.getSharedPreferences("prayer_display", Context.MODE_PRIVATE).edit()
                    .putString("adhan_settings", settings.toString()).apply();
            AdhanScheduler.schedule(context);
            return true;
        } catch (Exception e) { return false; }
    }
    @JavascriptInterface public String getBackgroundState(int intervalMinutes, int imageCount) {
        int count = Math.max(1, imageCount);
        long interval = Math.max(1, intervalMinutes) * 60_000L;
        synchronized (PrayerBridge.class) {
            android.content.SharedPreferences prefs = context.getSharedPreferences("prayer_display", Context.MODE_PRIVATE);
            long now = System.currentTimeMillis();
            int index = prefs.getInt("background_index", 0) % count;
            long changedAt = prefs.getLong("background_changed_at", now);
            if (now - changedAt >= interval) {
                long steps = Math.max(1, (now - changedAt) / interval);
                index = (int)((index + steps) % count);
                changedAt += steps * interval;
                prefs.edit().putInt("background_index", index).putLong("background_changed_at", changedAt).apply();
            } else if (!prefs.contains("background_changed_at")) {
                prefs.edit().putInt("background_index", index).putLong("background_changed_at", now).apply();
            }
            JSONObject state = new JSONObject();
            try { state.put("index", index); state.put("changedAt", changedAt); }
            catch (Exception ignored) { }
            return state.toString();
        }
    }    @JavascriptInterface public boolean saveAdhan(String encoded) {
        try {
            byte[] bytes = Base64.decode(encoded, Base64.DEFAULT);
            if (bytes.length > 15_000_000) return false;
            try (FileOutputStream out = new FileOutputStream(new File(context.getFilesDir(), "adhan.mp3"))) {
                out.write(bytes);
            }
            return true;
        } catch (Exception e) { return false; }
    }
    @JavascriptInterface public String getAdhanUrl() {
        return "file://" + new File(context.getFilesDir(), "adhan.mp3").getAbsolutePath();
    }
    @JavascriptInterface public void openScreensaverSettings() {
        try {
            Intent intent = new Intent(Settings.ACTION_DREAM_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(intent);
        } catch (Exception ignored) { }
    }
    @JavascriptInterface public void openWifiSettings() { openSettings("android.settings.WIFI_SETTINGS"); }
    @JavascriptInterface public String getNetworkType() {
        try {
            ConnectivityManager manager = (ConnectivityManager)context.getSystemService(Context.CONNECTIVITY_SERVICE);
            Network network = manager.getActiveNetwork();
            NetworkCapabilities caps = network == null ? null : manager.getNetworkCapabilities(network);
            if (caps != null) {
                if (caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) return "ETHERNET";
                if (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) return "WIFI";
            }
            NetworkInfo info = manager.getActiveNetworkInfo();
            if (info != null && info.getType() == ConnectivityManager.TYPE_ETHERNET) return "ETHERNET";
        } catch (Exception ignored) { }
        return "WIFI";
    }
    @JavascriptInterface public void openNetworkSettings() {
        if ("ETHERNET".equals(getNetworkType())) {
            try {
                Intent sonyNetwork = new Intent().setClassName("com.android.tv.settings",
                        "com.sony.dtv.settings.connectivity.NetworkActivity")
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                context.startActivity(sonyNetwork);
                return;
            } catch (Exception ignored) { }
        }
        openSettings("android.settings.WIFI_SETTINGS");
    }
    @JavascriptInterface public void openInputSettings() { openSettings("android.settings.TV_INPUT_SETTINGS"); }
    @JavascriptInterface public void openDeviceSettings() { openSettings(Settings.ACTION_SETTINGS); }
    private void openSettings(String action) {
        try {
            Intent intent = new Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(intent);
        } catch (Exception e) {
            if (!Settings.ACTION_SETTINGS.equals(action)) openSettings(Settings.ACTION_SETTINGS);
        }
    }
    @JavascriptInterface public void openTvHome() {
        try {
            Intent intent = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(intent);
        } catch (Exception ignored) { }
    }
    @JavascriptInterface public String getTvApps() {
        try {
            PackageManager pm = context.getPackageManager();
            Intent query = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER);
            List<ResolveInfo> apps = pm.queryIntentActivities(query, 0);
            if (apps.isEmpty()) {
                query.removeCategory(Intent.CATEGORY_LEANBACK_LAUNCHER);
                query.addCategory(Intent.CATEGORY_LAUNCHER);
                apps = pm.queryIntentActivities(query, 0);
            }
            Collections.sort(apps, Comparator.comparing(a -> String.valueOf(a.loadLabel(pm)).toLowerCase(Locale.ROOT)));
            org.json.JSONArray list = new org.json.JSONArray();
            Set<String> seen = new HashSet<>();
            for (ResolveInfo info : apps) {
                String pkg = info.activityInfo.packageName;
                if (pkg.equals(context.getPackageName()) || !seen.add(pkg)) continue;
                JSONObject app = new JSONObject();
                app.put("name", String.valueOf(info.loadLabel(pm)));
                app.put("package", pkg);
                Drawable icon = info.loadIcon(pm);
                Bitmap bitmap = Bitmap.createBitmap(88, 88, Bitmap.Config.ARGB_8888);
                Canvas canvas = new Canvas(bitmap);
                icon.setBounds(0, 0, canvas.getWidth(), canvas.getHeight());
                icon.draw(canvas);
                ByteArrayOutputStream png = new ByteArrayOutputStream();
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, png);
                app.put("icon", "data:image/png;base64," + Base64.encodeToString(png.toByteArray(), Base64.NO_WRAP));
                bitmap.recycle();
                list.put(app);
            }
            return list.toString();
        } catch (Exception e) { return "[]"; }
    }
    @JavascriptInterface public void launchApp(String packageName) {
        try {
            PackageManager pm = context.getPackageManager();
            Intent intent = pm.getLeanbackLaunchIntentForPackage(packageName);
            if (intent == null) intent = pm.getLaunchIntentForPackage(packageName);
            if (intent != null) context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (Exception ignored) { }
    }
    @JavascriptInterface public String getWeather() {
        if (System.currentTimeMillis() - lastWeatherFetch > 1_800_000) refreshWeather();
        return weather;
    }
    @JavascriptInterface public void loadQuranCatalog() {
        worker.execute(() -> {
            try {
                JSONObject reciterRoot = new JSONObject(fetchText("https://www.mp3quran.net/api/v3/reciters?language=eng"));
                JSONObject surahRoot = new JSONObject(fetchText("https://www.mp3quran.net/api/v3/suwar?language=eng"));
                org.json.JSONArray reciters = new org.json.JSONArray();
                org.json.JSONArray source = reciterRoot.optJSONArray("reciters");
                if (source != null) for (int i=0;i<source.length();i++) {
                    JSONObject r=source.optJSONObject(i); if(r==null)continue;
                    org.json.JSONArray reads=r.optJSONArray("moshaf");
                    if(reads==null){JSONObject one=r.optJSONObject("moshaf");if(one!=null){reads=new org.json.JSONArray();reads.put(one);}}
                    if(reads==null)continue;
                    for(int j=0;j<reads.length();j++){
                        JSONObject read=reads.optJSONObject(j); if(read==null||read.optInt("surah_total",0)<114)continue;
                        JSONObject item=new JSONObject();item.put("name",r.optString("name"));
                        item.put("server",read.optString("server"));item.put("surahList",read.optString("surah_list"));reciters.put(item);
                    }
                }
                JSONObject result=new JSONObject();result.put("reciters",reciters);result.put("surahs",surahRoot.optJSONArray("suwar"));
                String payload=JSONObject.quote(result.toString());
                if(web!=null)web.post(()->web.evaluateJavascript("window.onQuranCatalog&&window.onQuranCatalog("+payload+")",null));
            }catch(Exception e){if(web!=null)web.post(()->web.evaluateJavascript("window.onQuranCatalog&&window.onQuranCatalog('')",null));}
        });
    }
    private String fetchText(String address) throws Exception {
        HttpURLConnection connection=(HttpURLConnection)new URL(address).openConnection();
        connection.setRequestProperty("User-Agent",BROWSER_USER_AGENT);
        connection.setRequestProperty("Accept","application/json,text/plain,*/*");
        connection.setConnectTimeout(15000);connection.setReadTimeout(20000);
        InputStream input=connection.getInputStream();ByteArrayOutputStream output=new ByteArrayOutputStream();
        byte[] buffer=new byte[8192];int count;while((count=input.read(buffer))>0&&output.size()<5_000_000)output.write(buffer,0,count);
        input.close();connection.disconnect();return new String(output.toByteArray(),StandardCharsets.UTF_8);
    }
    private void refreshWeather() {
        if (System.currentTimeMillis() - lastWeatherFetch < 1_800_000) return;
        lastWeatherFetch = System.currentTimeMillis();
        worker.execute(() -> {
            try {
                URL url = new URL("https://api.open-meteo.com/v1/forecast?latitude=-43.5321&longitude=172.6362&current=temperature_2m,weather_code&timezone=Pacific%2FAuckland");
                HttpURLConnection connection = (HttpURLConnection)url.openConnection();
                connection.setConnectTimeout(12000); connection.setReadTimeout(12000);
                InputStream input = connection.getInputStream();
                ByteArrayOutputStream output = new ByteArrayOutputStream();
                byte[] buffer = new byte[4096]; int count;
                while ((count = input.read(buffer)) > 0 && output.size() < 200_000) output.write(buffer, 0, count);
                input.close(); connection.disconnect();
                JSONObject root = new JSONObject(new String(output.toByteArray(), StandardCharsets.UTF_8));
                JSONObject current = root.getJSONObject("current");
                int code = current.getInt("weather_code");
                JSONObject data = new JSONObject();
                data.put("place", "Christchurch");
                data.put("temp", Math.round(current.getDouble("temperature_2m")) + "°C");
                data.put("label", weatherLabel(code));
                weather = data.toString();
                context.getSharedPreferences("prayer_display", Context.MODE_PRIVATE).edit()
                        .putString("weather_cache", weather).apply();
                String payload = JSONObject.quote(weather);
                if (web != null) web.post(() -> web.evaluateJavascript(
                        "window.onWeatherData && window.onWeatherData(" + payload + ")", null));
            } catch (Exception ignored) { }
        });
    }
    private String weatherLabel(int code) {
        if (code == 0) return "Clear";
        if (code <= 3) return "Partly cloudy";
        if (code == 45 || code == 48) return "Fog";
        if (code <= 67) return "Rain";
        if (code <= 77) return "Snow";
        if (code <= 82) return "Showers";
        if (code >= 95) return "Thunderstorm";
        return "Cloudy";
    }
    public void close() { worker.shutdownNow(); }
}
