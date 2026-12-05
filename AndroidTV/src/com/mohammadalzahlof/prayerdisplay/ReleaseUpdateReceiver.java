package www.alzahlof.com;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.net.Uri;
import android.os.Build;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class ReleaseUpdateReceiver extends BroadcastReceiver {
    private static final String REPOSITORY = "https://api.github.com/repos/Alzahlof/alzahlof-tv/releases/latest";
    private static final String CHANNEL = "app_updates";
    private static final int NOTIFICATION_ID = 271104;
    private static final long CHECK_INTERVAL = 12L * 60L * 60L * 1000L;

    @Override public void onReceive(Context context, Intent intent) {
        final PendingResult pending = goAsync();
        ExecutorService worker = Executors.newSingleThreadExecutor();
        worker.execute(() -> {
            try { check(context); }
            finally { pending.finish(); worker.shutdown(); }
        });
    }

    static void checkNow(Context context) {
        Intent check = new Intent(context, ReleaseUpdateReceiver.class)
                .setAction("www.alzahlof.com.CHECK_RELEASE_UPDATE");
        context.sendBroadcast(check);
    }

    static void schedule(Context context) {
        AlarmManager manager = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (manager == null) return;
        Intent check = new Intent(context, ReleaseUpdateReceiver.class)
                .setAction("www.alzahlof.com.CHECK_RELEASE_UPDATE");
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= 23) flags |= PendingIntent.FLAG_IMMUTABLE;
        PendingIntent pending = PendingIntent.getBroadcast(context, 271104, check, flags);
        manager.setInexactRepeating(AlarmManager.RTC_WAKEUP,
                System.currentTimeMillis() + 15L * 60L * 1000L, CHECK_INTERVAL, pending);
    }

    private static void check(Context context) {
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(REPOSITORY).openConnection();
            connection.setRequestProperty("Accept", "application/vnd.github+json");
            connection.setRequestProperty("User-Agent", "Alzahlof-TV-Android");
            connection.setConnectTimeout(10000);
            connection.setReadTimeout(10000);
            int status = connection.getResponseCode();
            if (status != 200) return;
            InputStream input = connection.getInputStream();
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            int count;
            while ((count = input.read(buffer)) > 0 && output.size() < 250_000) output.write(buffer, 0, count);
            input.close();
            JSONObject release = new JSONObject(new String(output.toByteArray(), StandardCharsets.UTF_8));
            String tag = release.optString("tag_name", "").trim();
            String url = release.optString("html_url", "").trim();
            if (tag.isEmpty() || url.isEmpty() || release.optBoolean("draft", true) || release.optBoolean("prerelease", false)) return;
            String current = currentVersion(context);
            if (compareVersions(tag, current) <= 0) return;
            android.content.SharedPreferences prefs = context.getSharedPreferences("release_updates", Context.MODE_PRIVATE);
            if (tag.equals(prefs.getString("last_notified_tag", ""))) return;
            showNotification(context, tag, url);
            prefs.edit().putString("last_notified_tag", tag).apply();
        } catch (Exception ignored) {
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    private static String currentVersion(Context context) throws Exception {
        PackageInfo info = context.getPackageManager().getPackageInfo(context.getPackageName(), 0);
        return info.versionName == null ? "1.0" : info.versionName;
    }

    private static int compareVersions(String remote, String local) {
        String[] a = remote.replaceFirst("(?i)^v", "").split("[.+-]");
        String[] b = local.replaceFirst("(?i)^v", "").split("[.+-]");
        int length = Math.max(a.length, b.length);
        for (int i = 0; i < length; i++) {
            int av = i < a.length ? leadingNumber(a[i]) : 0;
            int bv = i < b.length ? leadingNumber(b[i]) : 0;
            if (av != bv) return Integer.compare(av, bv);
        }
        return 0;
    }

    private static int leadingNumber(String part) {
        int end = 0;
        while (end < part.length() && Character.isDigit(part.charAt(end))) end++;
        if (end == 0) return 0;
        try { return Integer.parseInt(part.substring(0, end)); }
        catch (NumberFormatException ignored) { return 0; }
    }

    private static void showNotification(Context context, String tag, String releaseUrl) {
        NotificationManager manager = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (manager == null) return;
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel channel = new NotificationChannel(CHANNEL, "App updates", NotificationManager.IMPORTANCE_DEFAULT);
            channel.setDescription("Notifications when a new Alzahlof TV release is available.");
            manager.createNotificationChannel(channel);
        }
        Intent open = new Intent(Intent.ACTION_VIEW, Uri.parse(releaseUrl)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= 23) flags |= PendingIntent.FLAG_IMMUTABLE;
        PendingIntent action = PendingIntent.getActivity(context, NOTIFICATION_ID, open, flags);
        Notification.Builder builder = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(context, CHANNEL) : new Notification.Builder(context);
        Notification notification = builder.setSmallIcon(android.R.drawable.stat_sys_download_done)
                .setContentTitle("Alzahlof TV update available")
                .setContentText("Version " + tag + " is ready to download.")
                .setStyle(new Notification.BigTextStyle().bigText("Version " + tag + " is available. Open the GitHub release page to download and install it."))
                .setContentIntent(action).setAutoCancel(true).build();
        manager.notify(NOTIFICATION_ID, notification);
    }
}
